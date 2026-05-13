package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidAccessAuthorizer;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * JPA 기반 레이드 구독 권한 검증 어댑터.
 *
 * <p>레이드 생성자 또는 활성 참여자(APPLIED, VERIFIED, COMPLETED)만 구독을 허용한다.
 * CANCELLED 참여 이력은 구독 권한으로 인정하지 않는다.</p>
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class JpaRaidAccessAuthorizer implements RaidAccessAuthorizer {

    private static final List<ParticipationStatus> ACTIVE_PARTICIPATION_STATUSES = List.of(
            ParticipationStatus.APPLIED,
            ParticipationStatus.VERIFIED,
            ParticipationStatus.COMPLETED
    );

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;

    /**
     * userId가 raidId 레이드의 생성자이거나 활성 참여자인지 DB에서 확인한다.
     *
     * @param userId 검증 대상 사용자 ID (null 불가)
     * @param raidId 구독 대상 레이드 ID (null 불가)
     * @throws BusinessException 구독 권한이 없는 경우 (RAID_ACCESS_DENIED)
     * @since 2026-05
     */
    @Override
    public void assertCanSubscribe(final UUID userId, final UUID raidId) {
        if (userId == null || raidId == null) {
            throw new IllegalArgumentException("userId and raidId are required");
        }
        if (this.raidRepository.existsByIdAndCreatorId(raidId, userId)) {
            return;
        }
        if (this.participationRepository.existsByRaidIdAndUserIdAndStatusIn(
                raidId, userId, ACTIVE_PARTICIPATION_STATUSES)) {
            return;
        }
        throw new BusinessException(EngagementErrorCode.RAID_ACCESS_DENIED);
    }
}
