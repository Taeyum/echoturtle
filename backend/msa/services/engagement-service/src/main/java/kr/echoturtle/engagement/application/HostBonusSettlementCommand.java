package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 시민 클린업 주최자 보너스 정산 명령.
 *
 * <p>{@link RewardSettlementService} listener 로부터 호출되어 독립 트랜잭션에서
 * 실제 정산 흐름을 수행한다. listener 와 트랜잭션 경계를 별도 component 로 분리한
 * 이유는 다음과 같다.</p>
 *
 * <ol>
 *   <li>같은 클래스 내 self-invocation 은 Spring AOP proxy 를 우회하여
 *       {@code @Transactional} 가 적용되지 않는다.</li>
 *   <li>listener 와 정산 메서드가 같은 클래스에 있고 listener 내부에서 try/catch 로
 *       정산 예외를 삼키면, tx interceptor 는 정상 반환으로 인식하여 이미 flush 된
 *       일부 변경 (예: HOST_BONUS dedup row) 을 commit 한다 — addPoints / 뱃지
 *       INSERT 가 실패한 부분 commit 상태가 만들어진다. 다음 재시도 시 dedup 으로
 *       skip 되어 영구히 누락된다.</li>
 *   <li>별도 component 로 분리하면 listener → helper 호출이 proxy 를 통과한다.
 *       정산 메서드 안에서 예외가 발생하면 tx interceptor 가 rollback 을 수행한 후
 *       예외를 listener 에 전파한다. listener 는 try/catch 로 외부 전파만 차단한다.</li>
 * </ol>
 *
 * @since 2026-05-20
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class HostBonusSettlementCommand {

    private final RaidRepository raidRepository;
    private final EngagementParticipationRepository participationRepository;
    private final TurtleStatsService turtleStatsService;

    /**
     * 주최자 보너스 정산을 독립 트랜잭션 (REQUIRES_NEW, timeout 30s) 안에서 수행한다.
     *
     * <p>raid 가 사라진 경우 (race) 정산을 SKIP 한다. 그 외에는 종료 시점 VERIFIED
     * 참여자 수를 1 회 집계한 후 {@link TurtleStatsService#awardCitizenHostBonus} 에
     * 위임한다.</p>
     *
     * <p>본 메서드 내부에서 발생한 {@link RuntimeException} 은 tx interceptor 가
     * 받아 rollback 한 뒤 호출자에게 다시 전파한다 — 즉 dedup row 적재와 포인트/뱃지
     * 갱신이 같은 transaction 안에 묶여 부분 commit 이 방지된다. 호출자
     * ({@link RewardSettlementService}) 는 외부 전파만 try/catch 로 차단한다.</p>
     *
     * @param event 레이드 완료 이벤트 (raidId 사용)
     * @since 2026-05-20
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 30)
    public void settle(final RaidCompletedEvent event) {
        final UUID raidId = event.raidId();
        final Raid raid = this.raidRepository.findById(raidId).orElse(null);
        if (raid == null) {
            log.warn("주최자 보너스 SKIP — raid not found, raidId={}", raidId);
            return;
        }
        final long verifiedCountLong = this.participationRepository.countByRaidIdAndStatusIn(
                raidId, List.of(ParticipationStatus.VERIFIED));
        final int verifiedCount = Math.toIntExact(verifiedCountLong);
        this.turtleStatsService.awardCitizenHostBonus(raid, verifiedCount);
        log.info("레이드 종료 후 주최자 보너스 평가 완료 — raidId={}, verifiedCount={}",
                raidId, verifiedCount);
    }
}
