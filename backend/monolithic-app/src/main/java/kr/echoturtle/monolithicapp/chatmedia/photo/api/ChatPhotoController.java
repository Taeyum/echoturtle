package kr.echoturtle.monolithicapp.chatmedia.photo.api;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.ConfirmRequest;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PhotoResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PresignRequest;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PresignResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoConfirmService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoDeleteService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoPresignService;
import kr.echoturtle.monolithicapp.chatmedia.photo.application.PhotoQueryService;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 레이드 사진 REST Controller.
 *
 * <p>GET 목록 조회는 공개 접근(permitAll)이나 RAID_ONLY 사진이 포함된 경우 참여자 검증을 수행한다.
 * POST presign/confirm은 JWT 인증 사용자 전용이며, 게스트 principal은 403을 반환한다.</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/chat/raids/{raidId}/photos")
@RequiredArgsConstructor
public class ChatPhotoController {

    private final PhotoPresignService photoPresignService;
    private final PhotoConfirmService photoConfirmService;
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
     * 사진 업로드를 위한 Presigned URL을 발급한다.
     *
     * <p>서버가 UUIDv7 기반 객체 키를 생성하며, 클라이언트 임의 키는 거부한다.</p>
     *
     * @param raidId       사진을 업로드할 레이드 ID
     * @param rawPrincipal 인증 principal. GuestPrincipal이면 403을 반환한다
     * @param request      Presigned URL 발급 요청 DTO
     * @return Presigned URL 응답 (201 Created)
     * @throws BusinessException 인증되지 않은 사용자인 경우 (HTTP 403)
     * @since 2026-04-23
     */
    @PostMapping("/presigned")
    public ResponseEntity<PresignResponse> presign(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final Object rawPrincipal,
            @Valid @RequestBody final PresignRequest request
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }
        final PhotoVisibility visibility = PhotoVisibility.valueOf(request.visibility());
        final PresignResponse response = this.photoPresignService.issuePresign(
                raidId, principal.userId(), request.contentType(), visibility);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * 클라이언트의 S3 업로드 완료를 확정한다.
     *
     * <p>objectKey 매칭 검증으로 타인의 presign 결과 도용을 방지한다.
     * 이미 확정된 사진에 대해 멱등성을 보장한다.</p>
     *
     * @param raidId       사진이 속한 레이드 ID
     * @param photoId      확정할 사진 ID
     * @param rawPrincipal 인증 principal. GuestPrincipal이면 403을 반환한다
     * @param request      업로드 확정 요청 DTO
     * @return 확정된 사진 응답 (200 OK)
     * @throws BusinessException 인증되지 않은 사용자인 경우 (HTTP 403)
     * @since 2026-04-23
     */
    @PostMapping("/{photoId}/confirm")
    public ResponseEntity<PhotoResponse> confirm(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId,
            @AuthenticationPrincipal final Object rawPrincipal,
            @Valid @RequestBody final ConfirmRequest request
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }
        final PhotoResponse response = this.photoConfirmService.confirm(
                raidId, photoId, principal.userId(), request.objectKey(), request.trashType());
        return ResponseEntity.ok(response);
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
