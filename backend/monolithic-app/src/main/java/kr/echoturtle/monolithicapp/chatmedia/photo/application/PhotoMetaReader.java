package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.Photo;
import kr.echoturtle.monolithicapp.chatmedia.photo.domain.PhotoVisibility;
import kr.echoturtle.monolithicapp.chatmedia.photo.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 사진 메타데이터 조회 및 접근 권한 검증 서비스.
 *
 * <p>DB 조회만 수행하며, 반드시 읽기 전용 트랜잭션 안에서 실행된다.
 * {@link PhotoBinaryService}와 빈을 분리하여 Spring AOP proxy를 통한
 * {@code @Transactional(readOnly = true)} 어노테이션이 실제로 적용되도록 보장한다.
 * ADMIN/SUPER_ADMIN 역할의 요청자는 RAID_ONLY 접근 제한을 우회한다.</p>
 *
 * @since 2026-05-08
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PhotoMetaReader {

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private final PhotoRepository photoRepository;
    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;

    /**
     * 사진 메타데이터를 조회하고 요청자의 접근 권한을 검증한다.
     *
     * <p>photo가 존재하지 않거나 confirmed=false 이면 {@code PHOTO_NOT_FOUND}를 던진다.
     * {@code RAID_ONLY} 사진에 대해서는 ADMIN/SUPER_ADMIN 역할이면 우회하고,
     * 그 외는 레이드 호스트 또는 참여자 여부를 확인한다.</p>
     *
     * @param raidId        레이드 ID
     * @param photoId       사진 ID
     * @param requesterId   요청자 사용자 ID (비로그인이면 null)
     * @param requesterRole 요청자 역할 (비로그인이면 null)
     * @return 사진 메타데이터
     * @throws BusinessException photo가 없거나 확정되지 않은 경우 (PHOTO_NOT_FOUND)
     * @throws BusinessException RAID_ONLY 사진에 비참여자가 접근한 경우 (PHOTO_NOT_PARTICIPANT)
     * @since 2026-05-08
     */
    public PhotoBinaryService.PhotoMeta read(
            final UUID raidId,
            final UUID photoId,
            final UUID requesterId,
            final String requesterRole) {

        final Photo photo = this.photoRepository.findById(photoId.toString())
                .filter(p -> p.getRaidId().equals(raidId))
                .filter(Photo::isConfirmed)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.PHOTO_NOT_FOUND));

        if (photo.getVisibility() == PhotoVisibility.RAID_ONLY) {
            this.validateRaidOnlyAccess(raidId, requesterId, requesterRole);
        }

        final String contentType = (photo.getContentType() != null && !photo.getContentType().isBlank())
                ? photo.getContentType()
                : DEFAULT_CONTENT_TYPE;

        return new PhotoBinaryService.PhotoMeta(photo.getObjectKey(), contentType, photoId);
    }

    private void validateRaidOnlyAccess(final UUID raidId, final UUID requesterId, final String requesterRole) {
        if (isAdminRole(requesterRole)) {
            return;
        }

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

    private boolean isAdminRole(final String role) {
        return "ADMIN".equals(role) || "SUPER_ADMIN".equals(role);
    }
}
