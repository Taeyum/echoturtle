package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.api.dto.PresignResponse;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.crosscut.s3.S3PresignedUrlIssuer;
import kr.echoturtle.monolithicapp.crosscut.s3.S3PresignedUrlIssuer.PresignedUploadUrl;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 사진 Presigned URL 발급 서비스.
 *
 * <p>서버가 UUIDv7 기반 객체 키를 생성하고 S3 Presigned PUT URL을 발급한다.
 * 클라이언트가 임의 키를 지정하는 것을 방지하기 위해 객체 키는 항상 서버에서 생성한다.
 * Presign 완료 후 {@code confirmed=false} 상태의 Photo 문서를 MongoDB에 저장한다.</p>
 *
 * <p>현재 레이드 존재 여부 검증에 {@link kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository}를
 * 직접 참조한다. RaidRepository 직접 의존은 후속 cross-domain ACL 적용 후 RaidQueryService로 교체 예정 (FU-001).</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhotoPresignService {

    private static final Duration PRESIGN_TTL = Duration.ofMinutes(5);
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp",
            "image/heic",
            "image/heif"
    );

    private final PhotoRepository photoRepository;
    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final UuidV7Generator uuidV7Generator;
    private final S3PresignedUrlIssuer s3PresignedUrlIssuer;

    /**
     * 지정된 레이드에 사진을 업로드하기 위한 Presigned URL을 발급한다.
     *
     * <p>객체 키는 {@code raids/{raidId}/photos/{uuidv7}.{ext}} 형태로 서버가 생성한다.
     * 발급과 동시에 {@code confirmed=false} 상태의 Photo 문서가 저장되며,
     * 클라이언트 업로드 완료 후 confirm 요청으로 확정해야 한다.</p>
     *
     * @param raidId      사진을 업로드할 레이드 ID
     * @param uploaderId  업로더 사용자 ID
     * @param contentType 업로드할 파일의 MIME 타입
     * @param visibility  공개 범위
     * @return Presigned URL 발급 응답 DTO
     * @throws BusinessException 레이드 미존재 시 ({@link ChatErrorCode#CHAT_RAID_NOT_FOUND}),
     *                           지원하지 않는 파일 형식 시 ({@link ChatErrorCode#PHOTO_UNSUPPORTED_TYPE})
     * @since 2026-04-23
     */
    public PresignResponse issuePresign(
            final UUID raidId,
            final UUID uploaderId,
            final String contentType,
            final PhotoVisibility visibility
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(uploaderId, "uploaderId는 필수입니다");
        Objects.requireNonNull(contentType, "contentType는 필수입니다");
        Objects.requireNonNull(visibility, "visibility는 필수입니다");

        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new BusinessException(ChatErrorCode.PHOTO_UNSUPPORTED_TYPE);
        }

        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND));
        validateUploadPermission(raid, uploaderId);

        final String photoId = this.uuidV7Generator.next().toString();
        final String extension = resolveExtension(contentType);
        final String objectKey = "raids/%s/photos/%s.%s".formatted(raidId, photoId, extension);

        final PresignedUploadUrl presigned = this.s3PresignedUrlIssuer.issueUploadUrl(objectKey, contentType, PRESIGN_TTL);

        final Photo photo = Photo.createPending(photoId, raidId, uploaderId, objectKey, visibility, contentType);
        this.photoRepository.save(photo);

        log.debug("사진 Presign 발급 완료 — photoId={}, raidId={}, uploaderId={}", photoId, raidId, uploaderId);
        return new PresignResponse(UUID.fromString(photoId), presigned.uploadUrl(), presigned.expiresIn(), presigned.objectKey());
    }

    /**
     * MIME 타입에서 파일 확장자를 추출한다.
     *
     * @param contentType MIME 타입 문자열
     * @return 파일 확장자 (jpg, png, webp, heic, heif)
     * @since 2026-04-23
     */
    private void validateUploadPermission(final Raid raid, final UUID uploaderId) {
        final boolean isHost = uploaderId.equals(raid.getCreatorId());
        final boolean isParticipant = this.participationRepository.existsByRaidIdAndUserId(raid.getId(), uploaderId);

        if (!isHost && !isParticipant) {
            throw new BusinessException(ChatErrorCode.PHOTO_VISIBILITY_FORBIDDEN);
        }
    }

    private String resolveExtension(final String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            case "image/heic" -> "heic";
            case "image/heif" -> "heif";
            default -> throw new BusinessException(ChatErrorCode.PHOTO_UNSUPPORTED_TYPE);
        };
    }
}
