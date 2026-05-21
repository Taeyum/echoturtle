package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.port.RaidPhotoPermission;
import kr.echoturtle.chatmedia.application.port.RaidPhotoPermissionPort;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * 사진 삭제 애플리케이션 서비스.
 *
 * <p>사진 메타데이터는 soft delete 로 즉시 조회에서 제외하고, object storage cleanup 은 outbox 이벤트로
 * 트랜잭션 밖 worker 에 위임한다.</p>
 *
 * @since 2026-05-13
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PhotoDeleteService {

    private final PhotoRepository photoRepository;
    private final RaidPhotoPermissionPort raidPhotoPermissionPort;
    private final ChatMediaEventPublisher eventPublisher;
    private final Clock clock;

    /**
     * 사진을 삭제 요청 상태로 전환한다.
     *
     * @param command 삭제 command
     * @throws BusinessException 사진이 없거나 권한이 없으면 발생
     * @since 2026-05-13
     */
    @Transactional
    public void delete(final PhotoDeleteCommand command) {
        final String photoIdText = command.photoId().toString();
        final Photo photo = this.photoRepository.findActiveByRaidIdAndId(command.raidId(), photoIdText)
                .orElseThrow(() -> new BusinessException(ChatMediaErrorCode.PHOTO_NOT_FOUND));

        if (!canDeleteWithLocalContext(command, photo) && !canDeleteWithEngagementContext(command, photo)) {
            throw new BusinessException(ChatMediaErrorCode.PHOTO_DELETE_FORBIDDEN);
        }

        final Instant now = Instant.now(this.clock);
        photo.markDeleteRequested(command.requesterId(), now);
        final Photo saved = this.photoRepository.save(photo);

        this.eventPublisher.publishPhotoDeleted(saved);
        this.eventPublisher.publishPhotoStorageDeleteRequested(saved);
    }

    private boolean canDeleteWithLocalContext(final PhotoDeleteCommand command, final Photo photo) {
        return isAdmin(command.requesterRole()) || photo.getUploaderId().equals(command.requesterId());
    }

    private boolean canDeleteWithEngagementContext(final PhotoDeleteCommand command, final Photo photo) {
        final RaidPhotoPermission permission = this.raidPhotoPermissionPort
                .resolve(command.raidId(), command.requesterId(), command.requesterRole())
                .withUploader(photo.getUploaderId());
        return permission.canDelete();
    }

    private boolean isAdmin(final String role) {
        return "ADMIN".equals(role) || "SUPER_ADMIN".equals(role);
    }
}
