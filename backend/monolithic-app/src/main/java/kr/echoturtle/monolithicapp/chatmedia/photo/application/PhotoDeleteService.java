package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.Objects;
import java.util.UUID;

/**
 * 사진 삭제 서비스.
 *
 * <p>업로더, 레이드 주최자, ADMIN, SUPER_ADMIN만 삭제할 수 있다.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PhotoDeleteService {

    private final PhotoRepository photoRepository;
    private final RaidRepository raidRepository;
    private final S3Client s3Client;
    private final S3Properties s3Properties;

    @Transactional
    public void delete(final UUID raidId, final UUID photoId, final UUID requesterId, final String requesterRole) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(photoId, "photoId는 필수입니다");
        Objects.requireNonNull(requesterId, "requesterId는 필수입니다");

        final Photo photo = this.photoRepository.findByRaidIdAndId(raidId, photoId.toString())
                .orElseThrow(() -> new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));
        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND));

        if (!canDelete(photo, raid, requesterId, requesterRole)) {
            throw new BusinessException(ChatErrorCode.PHOTO_DELETE_FORBIDDEN);
        }

        deleteObjectQuietly(photo.getObjectKey(), photoId);
        this.photoRepository.delete(photo);
        log.debug("사진 삭제 완료 - raidId={}, photoId={}, requesterId={}", raidId, photoId, requesterId);
    }

    private boolean canDelete(final Photo photo, final Raid raid, final UUID requesterId, final String requesterRole) {
        return requesterId.equals(photo.getUploaderId())
                || requesterId.equals(raid.getCreatorId())
                || "ADMIN".equals(requesterRole)
                || "SUPER_ADMIN".equals(requesterRole);
    }

    private void deleteObjectQuietly(final String objectKey, final UUID photoId) {
        try {
            this.s3Client.deleteObject((builder) -> builder.bucket(this.s3Properties.bucket()).key(objectKey));
        } catch (RuntimeException e) {
            log.warn("사진 객체 삭제 실패. 메타데이터 삭제는 계속 진행합니다. photoId={}, objectKey={}", photoId, objectKey, e);
        }
    }
}
