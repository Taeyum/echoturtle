package kr.echoturtle.chatmedia.api;

import jakarta.validation.Valid;
import kr.echoturtle.chatmedia.api.dto.PhotoConfirmRequest;
import kr.echoturtle.chatmedia.api.dto.PhotoCursorResponse;
import kr.echoturtle.chatmedia.api.dto.PhotoPresignRequest;
import kr.echoturtle.chatmedia.api.dto.PhotoResponse;
import kr.echoturtle.chatmedia.api.dto.PresignedUrlResponse;
import kr.echoturtle.chatmedia.application.PhotoBinaryService;
import kr.echoturtle.chatmedia.application.PhotoBinaryService.PhotoBinary;
import kr.echoturtle.chatmedia.application.PhotoDeleteCommand;
import kr.echoturtle.chatmedia.application.PhotoDeleteService;
import kr.echoturtle.chatmedia.application.PhotoConfirmService;
import kr.echoturtle.chatmedia.application.PhotoService;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileResolver;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileSnapshot;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 채팅 사진 REST 컨트롤러.
 *
 * <p>monolith canonical endpoint 와 1:1 parity 를 유지한다.
 * presign → S3 직접 업로드 → confirm 흐름을 담당한다.
 * 삭제 요청은 soft delete 와 outbox storage cleanup 으로 처리한다.</p>
 *
 * @since 2026-05-12
 */
@RestController
@RequestMapping("/api/v1/chat/raids/{raidId}/photos")
@RequiredArgsConstructor
public class ChatPhotoController {

    private static final long CACHE_MAX_AGE_SECONDS = 86_400L;

    private final PhotoService photoService;
    private final PhotoConfirmService photoConfirmService;
    private final PhotoDeleteService photoDeleteService;
    private final PhotoBinaryService photoBinaryService;
    private final RaidPhotoPermissionPort raidPhotoPermissionPort;
    private final UploaderProfileResolver uploaderProfileResolver;
    private final PhotoStoragePort photoStoragePort;

    /**
     * 사진 S3 직접 업로드를 위한 presigned URL 을 발급한다.
     *
     * <p>서버가 UUIDv7 photoId 와 objectKey 를 생성하고 Photo 문서를 pending 상태로 저장한다.
     * 클라이언트는 uploadUrl 로 PUT 업로드 후 confirm 요청을 전송해야 한다.</p>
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
        final String objectKey = buildObjectKey(raidId, normalized.contentType());

        final Photo photo = this.photoService.savePending(
                raidId,
                principal.userId(),
                objectKey,
                normalized.visibility(),
                normalized.contentType()
        );

        final PhotoStoragePort.PresignResult presignResult =
                this.photoStoragePort.presignPut(objectKey, normalized.contentType());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(new PresignedUrlResponse(
                        photo.getId(),
                        presignResult.uploadUrl(),
                        presignResult.expiresIn(),
                        photo.getObjectKey()
                ));
    }

    /**
     * 사진 업로드를 확정한다.
     *
     * <p>{@code objectKey} 매칭과 {@code photoId} 일치 검증으로 타인의 presign 결과 도용 + ID 조작을 차단하고
     * Photo 를 confirmed 상태로 전환한다.
     * 이미 confirmed 인 경우 멱등 반환하며 이벤트를 재발행하지 않는다.
     * 본 endpoint 는 일반 활동 사진의 확정만 담당하며 쓰레기 종류별 link 생성은 IoT/수거 path 의 책임이다.</p>
     *
     * @param raidId    레이드 ID
     * @param photoId   확정할 사진 ID
     * @param req       confirm 요청 (objectKey)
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
                req.objectKey()
        );
        final UploaderProfileSnapshot uploader = this.uploaderProfileResolver
                .resolveAll(List.of(photo.getUploaderId()))
                .get(photo.getUploaderId());
        return ResponseEntity.ok(PhotoResponse.from(raidId, photo, uploader, true));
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
        final RaidPhotoPermission permission = resolvePermissionOrPublic(raidId, rawPrincipal);
        final boolean canReadRaidOnly = permission != null && permission.canReadRaidOnly();
        final List<Photo> fetched = this.photoService.listPhotos(raidId, canReadRaidOnly, cursor, size + 1);
        final Map<UUID, UploaderProfileSnapshot> profiles = this.uploaderProfileResolver.resolveAll(
                fetched.stream()
                        .map(Photo::getUploaderId)
                        .toList()
        );
        final List<PhotoResponse> responses = fetched.stream()
                .map(p -> PhotoResponse.from(
                        raidId,
                        p,
                        profiles.get(p.getUploaderId()),
                        canDeletePhoto(p, permission, rawPrincipal)
                ))
                .toList();
        return PhotoCursorResponse.of(responses, size);
    }

    /**
     * 사진을 삭제 요청 상태로 전환한다.
     *
     * @param raidId       레이드 ID
     * @param photoId      사진 ID
     * @param rawPrincipal SecurityContext principal
     * @return 204 No Content
     * @since 2026-05-13
     */
    @DeleteMapping("/{photoId}")
    public ResponseEntity<Void> delete(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatMediaErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }

        this.photoDeleteService.delete(new PhotoDeleteCommand(
                raidId,
                photoId,
                principal.userId(),
                principal.role()
        ));
        return ResponseEntity.noContent().build();
    }

    /**
     * 사진 binary 스트림을 반환한다.
     *
     * <p>monolithic 의 {@code ChatPhotoBinaryController} 와 동일하게 권한 검증 후 S3 객체를 직접
     * relay 한다. PUBLIC 사진은 비인증 사용자도 조회 가능, RAID_ONLY 사진은 raid 참여자/주최자/관리자만 허용.
     * Cache-Control 은 1 일 private, ETag 는 S3 발급값 그대로 사용한다.</p>
     *
     * @param raidId       레이드 ID
     * @param photoId      사진 ID
     * @param rawPrincipal SecurityContext principal (optional, 비인증이면 anonymous 객체)
     * @return 200 OK + binary stream + Cache-Control + ETag
     * @since 2026-05-18
     */
    @GetMapping("/{photoId}/binary")
    public ResponseEntity<StreamingResponseBody> binary(
            @PathVariable final UUID raidId,
            @PathVariable final UUID photoId,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        final UUID requesterId = rawPrincipal instanceof UserPrincipal principal ? principal.userId() : null;
        final String requesterRole = rawPrincipal instanceof UserPrincipal principal ? principal.role() : null;

        final PhotoBinary binary = this.photoBinaryService.fetchBinary(raidId, photoId, requesterId, requesterRole);

        final HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(
                CacheControl.maxAge(CACHE_MAX_AGE_SECONDS, TimeUnit.SECONDS).cachePrivate().getHeaderValue()
        );
        headers.setETag(binary.etag());

        final StreamingResponseBody body = outputStream -> {
            try (InputStream inputStream = binary.stream()) {
                inputStream.transferTo(outputStream);
                outputStream.flush();
            }
        };

        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.parseMediaType(binary.contentType()))
                .body(body);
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

    private RaidPhotoPermission resolvePermissionOrPublic(final UUID raidId, final Object rawPrincipal) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            return null;
        }
        try {
            return this.raidPhotoPermissionPort.resolve(raidId, principal.userId(), principal.role());
        } catch (final BusinessException e) {
            if (e.getErrorCode() == ChatMediaErrorCode.PHOTO_PERMISSION_UNAVAILABLE) {
                return null;
            }
            throw e;
        }
    }

    private boolean canDeletePhoto(
            final Photo photo,
            final RaidPhotoPermission permission,
            final Object rawPrincipal
    ) {
        if (permission != null) {
            return permission.withUploader(photo.getUploaderId()).canDelete();
        }
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            return false;
        }
        return isAdmin(principal.role()) || photo.getUploaderId().equals(principal.userId());
    }

    private boolean isAdmin(final String role) {
        return "ADMIN".equals(role) || "SUPER_ADMIN".equals(role);
    }
}
