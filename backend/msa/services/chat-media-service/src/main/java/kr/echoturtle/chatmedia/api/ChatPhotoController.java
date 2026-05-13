package kr.echoturtle.chatmedia.api;

import jakarta.validation.Valid;
import kr.echoturtle.chatmedia.api.dto.PhotoConfirmRequest;
import kr.echoturtle.chatmedia.api.dto.PhotoCursorResponse;
import kr.echoturtle.chatmedia.api.dto.PhotoPresignRequest;
import kr.echoturtle.chatmedia.api.dto.PhotoResponse;
import kr.echoturtle.chatmedia.api.dto.PresignedUrlResponse;
import kr.echoturtle.chatmedia.application.PhotoConfirmService;
import kr.echoturtle.chatmedia.application.PhotoService;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 채팅 사진 REST 컨트롤러.
 *
 * <p>monolith canonical endpoint 와 1:1 parity 를 유지한다.
 * presign → S3 직접 업로드 → confirm 흐름을 담당한다.
 * DELETE 엔드포인트와 PhotoResponse 의 uploader/canDelete 필드는 MR-4 followup 에서 추가된다.</p>
 *
 * @since 2026-05-12
 */
@RestController
@RequestMapping("/api/v1/chat/raids/{raidId}/photos")
@RequiredArgsConstructor
public class ChatPhotoController {

    private final PhotoService photoService;
    private final PhotoConfirmService photoConfirmService;

    /**
     * 사진 S3 직접 업로드를 위한 presigned URL 을 발급한다.
     *
     * <p>서버가 UUIDv7 photoId 와 objectKey 를 생성하고 Photo 문서를 pending 상태로 저장한다.
     * 클라이언트는 presignedUrl 로 PUT 업로드 후 confirm 요청을 전송해야 한다.</p>
     *
     * @param raidId    레이드 ID
     * @param req       presign 요청 (contentType, visibility)
     * @param principal 인증된 사용자 principal
     * @return 201 Created + {@link PresignedUrlResponse}
     * @since 2026-05-12
     */
    @PostMapping("/presigned")
    public ResponseEntity<PresignedUrlResponse> presign(
            @PathVariable final UUID raidId,
            @Valid @RequestBody final PhotoPresignRequest req,
            @AuthenticationPrincipal final UserPrincipal principal
    ) {
        final PhotoPresignRequest normalized = req.withDefaultVisibility();
        final Photo photo = this.photoService.savePending(
                raidId,
                principal.userId(),
                buildObjectKey(raidId, normalized.contentType()),
                normalized.visibility(),
                normalized.contentType()
        );

        // Phase 1: presigned URL 은 binary endpoint 경로로 임시 대체 (S3 클라이언트 미구현)
        final String presignedUrl = "/api/v1/chat/raids/" + raidId + "/photos/" + photo.getId() + "/binary";
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(new PresignedUrlResponse(photo.getId(), presignedUrl, photo.getObjectKey()));
    }

    /**
     * 사진 업로드를 확정하고 쓰레기 종류와 연결한다.
     *
     * <p>objectKey 와 trashType 을 검증하여 Photo 를 confirmed 상태로 전환하고
     * TrashPhoto link 를 생성한다. 동일 trashType 으로 재확정 시 멱등 처리된다.</p>
     *
     * @param raidId    레이드 ID
     * @param photoId   확정할 사진 ID
     * @param req       confirm 요청 (objectKey, trashType)
     * @param principal 인증된 사용자 principal
     * @return 200 OK + {@link PhotoResponse}
     * @since 2026-05-12
     */
    @PostMapping("/{photoId}/confirm")
    public ResponseEntity<PhotoResponse> confirm(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId,
            @Valid @RequestBody final PhotoConfirmRequest req,
            @AuthenticationPrincipal final UserPrincipal principal
    ) {
        final Photo photo = this.photoConfirmService.confirm(
                raidId,
                photoId,
                principal.userId(),
                req.objectKey(),
                req.trashType()
        );
        return ResponseEntity.ok(PhotoResponse.from(raidId, photo));
    }

    /**
     * 레이드 사진 목록을 cursor pagination 으로 조회한다.
     *
     * <p>인증된 사용자는 PUBLIC + RAID_ONLY 사진을 모두 볼 수 있다.
     * 미인증 요청(rawPrincipal 이 UserPrincipal 이 아닌 경우)은 PUBLIC 사진만 반환된다.</p>
     *
     * @param raidId       레이드 ID
     * @param cursor       마지막으로 수신한 사진 ID (null 이면 첫 페이지)
     * @param size         페이지 크기 (기본값 20)
     * @param rawPrincipal SecurityContext principal (optional)
     * @return 200 OK + {@link PhotoCursorResponse}
     * @since 2026-05-12
     */
    @GetMapping
    public PhotoCursorResponse list(
            @PathVariable final UUID raidId,
            @RequestParam(required = false) final String cursor,
            @RequestParam(defaultValue = "20") final int size,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        final boolean canReadRaidOnly = rawPrincipal instanceof UserPrincipal;
        final List<Photo> fetched = this.photoService.listPhotos(raidId, canReadRaidOnly, cursor, size + 1);
        final List<PhotoResponse> responses = fetched.stream()
                .map(p -> PhotoResponse.from(raidId, p))
                .toList();
        return PhotoCursorResponse.of(responses, size);
    }

    /**
     * 사진 binary 스트림을 반환한다.
     *
     * <p>Phase 1 placeholder — S3 직접 스트리밍 미구현으로 501 Not Implemented 반환.</p>
     *
     * @param raidId  레이드 ID
     * @param photoId 사진 ID
     * @return 501 Not Implemented
     * @since 2026-05-12
     */
    @GetMapping("/{photoId}/binary")
    public ResponseEntity<Void> binary(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId
    ) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    /**
     * S3 객체 키를 생성한다.
     *
     * <p>형식: {@code raids/{raidId}/photos/{timestamp}.{ext}}</p>
     *
     * @param raidId      레이드 ID
     * @param contentType MIME 타입 (image/jpeg 등)
     * @return 생성된 S3 객체 키
     */
    private String buildObjectKey(final UUID raidId, final String contentType) {
        final String ext = contentType.substring(contentType.lastIndexOf('/') + 1);
        return "raids/" + raidId + "/photos/" + System.currentTimeMillis() + "." + ext;
    }
}
