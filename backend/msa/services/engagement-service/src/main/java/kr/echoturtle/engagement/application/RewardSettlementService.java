package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 레이드 종료 후 부가 보상을 정산하는 listener.
 *
 * <p>본 클래스는 raid 완료 트랜잭션이 commit 된 직후 동작하는
 * {@link TransactionalEventListener AFTER_COMMIT} listener 만 담당한다. 실제 정산
 * 흐름은 트랜잭션 경계를 분리하기 위해 {@link HostBonusSettlementCommand} 에
 * 위임한다. helper component 를 거치면 Spring AOP proxy 가 통과되어 helper 의
 * {@code @Transactional(REQUIRES_NEW)} 가 정상 적용되고, 정산 흐름 중 예외가
 * 발생하면 tx interceptor 가 rollback 을 수행한 뒤 본 listener 로 전파된다.</p>
 *
 * <p>본 listener 는 같은 service 내부 정산을 trigger 하는 in-process Spring event
 * 채널이다. Outbox 로 발행되는 {@code turtle.raid.lifecycle.v1} 은 user-service 등
 * cross-service fan-out 용도라 채널 의도가 다르다 — 같은 record 가 두 채널로
 * 발행되더라도 의도가 분리되어 있다. {@code common-archunit-rules} 의
 * {@code NoSelfConsume} 정책에 따라 same-service 내부 후속 처리는 Kafka self-consume
 * 대신 본 채널을 사용한다.</p>
 *
 * <p><b>비동기 처리 보류:</b> 본 listener 는 의도상 {@code @Async} 비동기로 동작해야
 * 하지만, 현 시점 engagement-service 부팅 환경에서 Spring {@code AsyncConfigurer}
 * bean 충돌 ({@code Only one AsyncConfigurer may exist}) 이 first-call lazy 초기화에서
 * 노출되어 비동기화를 잠정 보류한다. framework wiring 충돌 진단과 비동기 복원은
 * 별도 follow-up 에서 진행한다.</p>
 *
 * @since 2026-05-20
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RewardSettlementService {

    private final HostBonusSettlementCommand hostBonusSettlementCommand;

    /**
     * 레이드 완료 이벤트를 수신하여 주최자 보너스 정산을 위임한다.
     *
     * <p>본 메서드는 트랜잭션을 직접 열지 않는다. 실제 정산은
     * {@link HostBonusSettlementCommand#settle} 가 {@code @Transactional(REQUIRES_NEW)}
     * 로 격리된 새 트랜잭션 안에서 수행한다. 그 안에서 발생한 예외는 tx interceptor
     * 가 rollback 한 뒤 본 listener 로 다시 전파된다 — 부분 commit (dedup row 만 적재,
     * 포인트/뱃지 누락) 시나리오가 차단된다.</p>
     *
     * <p>전파된 {@link RuntimeException} 은 본 메서드에서 catch 하여 ERROR 로그만
     * 남기고 호출자 (event publisher) 에게 다시 전파하지 않는다 — raid 완료 API 응답이
     * 정산 실패로 5xx 가 되는 불일치를 막기 위함이다.</p>
     *
     * @param event 레이드 완료 이벤트 (raidId 포함)
     * @since 2026-05-20
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRaidCompleted(final RaidCompletedEvent event) {
        try {
            this.hostBonusSettlementCommand.settle(event);
        } catch (final RuntimeException e) {
            log.error("Host bonus settlement failed. raidId={}", event.raidId(), e);
        }
    }
}
