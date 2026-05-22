package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.dto.PhotoPermissionSnapshot;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 사진 업로드 권한 snapshot 을 조회하는 application 서비스.
 *
 * <p>{@code PhotoPermissionInternalController} 가 cross-service (chat-media-service) 의
 * fallback path 를 위해 호출한다. controller 가 infrastructure repository 에 직접 의존하지
 * 않도록 application 계층에서 raid + participation 조회를 책임진다.</p>
 *
 * @since 2026-05-22
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PhotoPermissionQueryService {

    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final EngagementParticipationRepository participationRepository;

    /**
     * 주어진 raid + user 에 대한 host/participant snapshot 을 반환한다.
     *
     * @param raidId 레이드 ID
     * @param userId 요청자 사용자 ID
     * @return host/participant snapshot
     * @throws BusinessException 레이드 미존재 (ENG_001)
     * @since 2026-05-22
     */
    public PhotoPermissionSnapshot findSnapshot(final UUID raidId, final UUID userId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        final Raid raid = this.raidRepository.findById(raidId)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));
        final boolean participant = this.participationRepository
                .findByRaidIdAndUserId(raidId, userId)
                .map(p -> ACTIVE_PARTICIPATION_STATUSES.contains(p.getStatus()))
                .orElse(false);
        return new PhotoPermissionSnapshot(raid.getCreatorId(), participant);
    }
}
