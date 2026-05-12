package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidAccessAuthorizer;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * JPA 기반 레이드 구독 권한 검증 어댑터.
 *
 * <p>{@link ParticipationRepository#existsByRaidIdAndUserId}를 통해
 * 참여 이력 존재 여부를 단일 EXISTS 쿼리로 확인한다.
 * 참여 상태 필터링 없이 참여 기록 자체의 존재만 확인하므로 취소된 참여자도 통과된다.</p>
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class JpaRaidAccessAuthorizer implements RaidAccessAuthorizer {

    private final ParticipationRepository participationRepository;

    /**
     * userId가 raidId 레이드의 참여자인지 DB에서 확인한다.
     *
     * @param userId 검증 대상 사용자 ID (null 불가)
     * @param raidId 구독 대상 레이드 ID (null 불가)
     * @throws BusinessException 참여 이력이 없는 경우 (RAID_ACCESS_DENIED)
     * @since 2026-05
     */
    @Override
    public void assertCanSubscribe(final UUID userId, final UUID raidId) {
        if (!this.participationRepository.existsByRaidIdAndUserId(raidId, userId)) {
            throw new BusinessException(EngagementErrorCode.RAID_ACCESS_DENIED);
        }
    }
}
