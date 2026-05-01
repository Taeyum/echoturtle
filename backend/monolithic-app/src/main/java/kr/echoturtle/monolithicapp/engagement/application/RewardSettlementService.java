package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

/**
 * 레이드 종료 후 부가 보상을 처리하는 서비스.
 *
 * <p>현재 정책상 레이드 완료 자체에는 일반 참여자 경험치를 지급하지 않는다.
 * 대신 시민 클린업 레이드가 정상 종료되었을 때 VERIFIED 참여자 수를 기준으로
 * 주최자 보너스를 계산한다.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RewardSettlementService {

    private final RaidRepository raidRepository;
    private final ParticipationRepository participationRepository;
    private final TurtleExperienceService turtleExperienceService;

    /**
     * @param event 레이드 완료 이벤트 (raidId, endAt 포함)
     * @since 2026-04-23
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRaidCompleted(final RaidCompletedEvent event) {
        final UUID raidId = event.raidId();
        final Raid raid = this.raidRepository.findById(raidId).orElse(null);
        if (raid == null) {
            log.warn("주최자 보너스 SKIP: raid not found. raidId={}", raidId);
            return;
        }

        final int verifiedCount = Math.toIntExact(this.participationRepository.countByRaidIdAndStatusIn(
                raidId,
                java.util.List.of(ParticipationStatus.VERIFIED)
        ));
        this.turtleExperienceService.awardCitizenHostBonus(raid, verifiedCount);
        log.info("레이드 종료 후 주최자 보너스 평가 완료: raidId={}, verifiedCount={}", raidId, verifiedCount);
    }
}
