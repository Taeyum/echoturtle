package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoDeleteService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoQueryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoUploadService;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * 레이드 사진 REST Controller.
 *
 * <p>GET 목록 조회는 공개 접근(permitAll)이나 RAID_ONLY 사진이 포함된 경우 참여자 검증을 수행한다.
 * POST 업로드는 JWT 인증 사용자 전용이며, 게스트 principal은 403을 반환한다.</p>
 *
 * <p>2026-05 Phase 8-B-2: S3 presigned URL 발급 + 클라이언트 직업로드 + confirm 2-단계 패턴을 폐기하고
 * 단일 multipart POST 1-단계 패턴으로 전환됨. 기존 {@code POST /presigned} 와
 * {@code POST /{photoId}/confirm} 엔드포인트는 제거되고 {@code POST /} (multipart) 로 통합됐다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/chat/raids/{raidId}/photos")
@RequiredArgsConstructor
public class ChatPhotoController {

    private static final String VISIBILITY_PATTERN = "PUBLIC|RAID_ONLY";

    private final PhotoUploadService photoUploadService;
    private final PhotoQueryService photoQueryService;
    private final PhotoDeleteService photoDeleteService;

    /**
     * 레이드의 확정된 사진 목록을 커서 페이지네이션으로 조회한다.
     *
     * <p>RAID_ONLY 가시성 사진이 포함된 경우 레이드 참여자만 조회할 수 있다.</p>
     *
     * @param raidId       레이드 ID
     * @param rawPrincipal 인증 principal (비인증이면 null)
     * @param cursor       커서 (마지막으로 수신한 사진 ID, 옵션)
     * @return 사진 커서 페이지네이션 응답 (200 OK)
     * @since 2026-04-23
     */
    @GetMapping
    public ResponseEntity<PhotoCursorResponse> listPhotos(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final Object rawPrincipal,
            @RequestParam(required = false) final String cursor
    ) {
        final UUID requesterId = rawPrincipal instanceof UserPrincipal principal ? principal.userId() : null;
        final String requesterRole = rawPrincipal instanceof UserPrincipal principal ? principal.role() : null;
        final PhotoCursorResponse response = this.photoQueryService.listPhotos(raidId, requesterId, requesterRole, cursor);
        return ResponseEntity.ok(response);
    }

    /**
     * 멀티파트로 사진 1건을 업로드한다.
     *
     * <p>2026-05 Phase 8-B-2: 기존 presigned PUT URL → S3 직업로드 → confirm 2-단계 패턴을 폐기하고
     * 이 엔드포인트가 단일 step 으로 모든 책임을 흡수한다 — 디스크 저장 / 메타데이터 영속 /
     * {@code PhotoConfirmedEvent} 발행. {@code Content-Type} 헤더는 신뢰하지 않고 본문 magic number 로
     * MIME 을 재판정한다 (JPEG / PNG / WebP 만 허용).</p>
     *
     * <pre>{@code
     * POST /api/v1/chat/raids/{raidId}/photos?visibility=PUBLIC
     * Content-Type: multipart/form-data; boundary=...
     *
     * --...
     * Content-Disposition: form-data; name="file"; filename="photo.jpg"
     * Content-Type: image/jpeg
     *
     * <binary>
     * --...--
     * }</pre>
     *
     * @param raidId       사진을 업로드할 레이드 ID
     * @param rawPrincipal 인증 principal. GuestPrincipal이면 403을 반환한다
     * @param visibility   공개 범위 (PUBLIC | RAID_ONLY)
     * @param file         multipart 파일 (필드명 {@code file})
     * @return 확정된 사진 응답 DTO (201 Created)
     * @throws BusinessException 인증되지 않은 사용자인 경우 (HTTP 403)
     * @since 2026-05
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PhotoResponse> upload(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final Object rawPrincipal,
            @NotBlank
            @Pattern(regexp = VISIBILITY_PATTERN, message = "공개 범위는 PUBLIC 또는 RAID_ONLY 이어야 합니다")
            @RequestParam("visibility") final String visibility,
            @RequestParam("file") final MultipartFile file
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }
        final PhotoVisibility visibilityEnum = PhotoVisibility.valueOf(visibility);
        final PhotoResponse response = this.photoUploadService.upload(
                raidId, principal.userId(), visibilityEnum, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * 레이드 사진을 삭제한다.
     *
     * <p>업로더, 레이드 주최자, {@code ADMIN}, {@code SUPER_ADMIN} 권한자만 삭제할 수 있다.
     * 삭제 성공 시 이후 목록 조회와 binary 조회에서 노출하지 않는다.</p>
     *
     * @param raidId       사진이 속한 레이드 ID
     * @param photoId      삭제할 사진 ID
     * @param rawPrincipal 인증 principal. {@code GuestPrincipal} 이거나 비인증이면 403 을 반환한다
     * @return 빈 응답 (204 No Content)
     * @throws BusinessException 게스트 사용자(403 {@code CHAT_006}) 또는 삭제 권한이 없는 경우(403 {@code CHAT_016})
     * @since 2026-05-08
     */
    @DeleteMapping("/{photoId}")
    public ResponseEntity<Void> delete(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }

        this.photoDeleteService.delete(raidId, photoId, principal.userId(), principal.role());
        return ResponseEntity.noContent().build();
    }
}
