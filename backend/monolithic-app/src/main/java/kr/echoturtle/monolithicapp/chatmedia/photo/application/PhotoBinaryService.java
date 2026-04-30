package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.io.InputStream;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 binary 스트림 조회 서비스.
 *
 * <p>DB에서 사진 메타 및 권한을 검증한 뒤 트랜잭션 범위 밖에서 MinIO getObject를 호출한다.
 * 외부 IO를 트랜잭션 안에 포함하지 않기 위해 {@link #fetchPhotoMeta}로 메타 조회를 분리한다.</p>
 *
 * @since 2026-04-26
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PhotoBinaryService {

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private final PhotoRepository photoRepository;
    private final ParticipationRepository participationRepository;
    private final RaidRepository raidRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;

    public record PhotoBinary(InputStream stream, String contentType, String etag) {}

    public PhotoBinary fetchBinary(final UUID raidId, final UUID photoId, final UUID requesterId) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");

        final PhotoMeta meta = this.fetchPhotoMeta(raidId, photoId, requesterId);
        return streamFromStorage(meta);
    }

    PhotoMeta fetchPhotoMeta(final UUID raidId, final UUID photoId, final UUID requesterId) {
        final Photo photo = this.photoRepository.findById(photoId.toString())
                .filter(p -> p.getRaidId().equals(raidId))
                .filter(Photo::isConfirmed)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));

        if (photo.getVisibility() == PhotoVisibility.RAID_ONLY) {
            validateRaidOnlyAccess(raidId, requesterId);
        }

        final String contentType = (photo.getContentType() != null && !photo.getContentType().isBlank())
                ? photo.getContentType()
                : DEFAULT_CONTENT_TYPE;

        return new PhotoMeta(photo.getObjectKey(), contentType, photoId);
    }

    private PhotoBinary streamFromStorage(final PhotoMeta meta) {
        final GetObjectRequest request = GetObjectRequest.builder()
                .bucket(this.s3Properties.bucket())
                .key(meta.objectKey())
                .build();

        final ResponseInputStream<GetObjectResponse> responseStream = this.s3Client.getObject(request);
        final String etag = "\"%s\"".formatted(meta.photoId());

        log.debug("사진 binary 스트림 조회 - photoId={}, objectKey={}", meta.photoId(), meta.objectKey());
        return new PhotoBinary(responseStream, meta.contentType(), etag);
    }

    private void validateRaidOnlyAccess(final UUID raidId, final UUID requesterId) {
        if (requesterId == null) {
            throw new BusinessException(ChatErrorCode.PHOTO_NOT_PARTICIPANT);
        }

        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND));
        final boolean isHost = requesterId.equals(raid.getCreatorId());
        final boolean isParticipant = this.participationRepository.existsByRaidIdAndUserId(raidId, requesterId);

        if (!isHost && !isParticipant) {
            throw new BusinessException(ChatErrorCode.PHOTO_NOT_PARTICIPANT);
        }
    }

    record PhotoMeta(String objectKey, String contentType, UUID photoId) {}
}
