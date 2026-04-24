package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.UUID;

/**
 * BR-RAID-007 보상 정산 서비스.
 *
 * <p>{@link RaidCompletedEvent}를 {@code AFTER_COMMIT} 단계에서 수신하여 레이드 완료 보상을 처리한다.
 * 레이드 트랜잭션이 완전히 커밋된 이후 실행됨을 보장하기 위해 {@code AFTER_COMMIT}을 사용한다.</p>
 *
 * <p>보상 대상 조건 (BR-RAID-007): {@code status=VERIFIED} + {@code actorStateAtCreation=REGISTERED}.
 * GUEST 참여자는 포인트·뱃지 적립에서 제외된다.</p>
 *
 * <p>동시성 전략: Optimistic Lock({@code @Version on Turtle}) 충돌 시 수동 재시도(최대 3회, 50ms 간격).
 * 재시도 제어는 본 클래스의 수동 루프에서 수행하고, 실제 쓰기 연산은 별도 Bean {@link TurtleStatsWriter}에
 * 위임한다. 같은 Bean에 재시도와 {@code @Transactional(REQUIRES_NEW)}를 선언하면 재시도 시 트랜잭션이
 * 재시작되지 않아 Optimistic Lock 재시도가 무의미해지므로 Bean을 분리한다.</p>
 *
 * <p>대량 처리 규칙 (transaction-management.md): 참여자가 1000명 이상이면 chunk(500) 단위로 처리한다.
 * 단일 트랜잭션 1000건 초과 금지.</p>
 *
 * @since 2026-04-23
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RewardSettlementService {

    private static final int CHUNK_SIZE = 500;
    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final long RETRY_BACKOFF_MS = 50L;

    private final ParticipationRepository participationRepository;
    private final TurtleStatsWriter turtleStatsWriter;

    /**
     * 레이드 완료 이벤트 핸들러 — 보상 대상 참여자에게 포인트와 뱃지를 정산한다.
     *
     * <p>BR-RAID-007: VERIFIED + REGISTERED 참여자만 보상 대상이다.
     * 참여자별로 {@link TurtleStatsWriter#settleOne}을 REQUIRES_NEW 트랜잭션으로 호출하여
     * 한 참여자의 실패가 다른 참여자 정산에 영향을 주지 않도록 격리한다.</p>
     *
     * <p>Optimistic Lock 3회 재시도 초과 시 RETRY_EXCEEDED 상태를 ActivityLog에 기록한다
     * (후속 알림 큐 발송은 별도 이슈에서 구현).</p>
     *
     * @param event 레이드 완료 이벤트 (raidId, endAt 포함)
     * @since 2026-04-23
     */
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRaidCompleted(final RaidCompletedEvent event) {
        List<Participation> targets = this.participationRepository
                .findByRaidIdAndStatusAndActorStateAtCreation(
                        event.raidId(),
                        ParticipationStatus.VERIFIED,
                        ActorState.REGISTERED
                );

        log.info("보상 정산 시작: raidId={}, 대상자={}", event.raidId(), targets.size());

        for (int i = 0; i < targets.size(); i += CHUNK_SIZE) {
            List<Participation> chunk = targets.subList(i, Math.min(i + CHUNK_SIZE, targets.size()));
            this.processChunk(event.raidId(), chunk);
        }

        log.info("보상 정산 완료: raidId={}", event.raidId());
    }

    /**
     * chunk 단위로 참여자별 정산을 수행한다.
     *
     * <p>의도적으로 {@code @Transactional} 없음 — {@link TurtleStatsWriter#settleOne}이
     * {@code REQUIRES_NEW}로 각 참여자를 독립 트랜잭션에서 실행한다. 본 메서드에 트랜잭션을 걸면
     * {@code REQUIRES_NEW} 중첩으로 커넥션 풀이 2배 소비된다.</p>
     *
     * <p>단일 참여자 실패(Optimistic Lock 재시도 초과 포함)는 해당 참여자의 RETRY_EXCEEDED ActivityLog
     * 기록 후 나머지 참여자 처리를 계속한다.</p>
     *
     * @param raidId 레이드 ID
     * @param chunk  처리할 참여자 목록 (최대 500명)
     * @since 2026-04-23
     */
    void processChunk(final UUID raidId, final List<Participation> chunk) {
        for (Participation participation : chunk) {
            boolean settled = false;
            OptimisticLockingFailureException lastException = null;

            for (int attempt = 1; attempt <= MAX_RETRY_ATTEMPTS; attempt++) {
                try {
                    this.turtleStatsWriter.settleOne(participation);
                    settled = true;
                    break;
                } catch (OptimisticLockingFailureException e) {
                    lastException = e;
                    log.warn("Optimistic Lock 충돌 재시도 {}/{}: participationId={}",
                            attempt, MAX_RETRY_ATTEMPTS, participation.getId());
                    if (attempt < MAX_RETRY_ATTEMPTS) {
                        this.sleepQuietly(RETRY_BACKOFF_MS);
                    }
                } catch (Exception e) {
                    log.error("보상 정산 실패 (재시도 불가): participationId={}, userId={}",
                            participation.getId(), participation.getUserId(), e);
                    break;
                }
            }

            if (!settled && lastException != null) {
                log.error("보상 정산 재시도 초과: participationId={}, userId={}",
                        participation.getId(), participation.getUserId(), lastException);
                this.turtleStatsWriter.recordRetryExceeded(participation);
            }
        }
    }

    /**
     * 지정 시간만큼 현재 스레드를 대기시킨다.
     *
     * <p>Optimistic Lock 재시도 간 back-off 용도로만 사용한다. 인터럽트 발생 시 로그 후 복원한다.</p>
     *
     * @param millis 대기 시간 (밀리초)
     * @since 2026-04-23
     */
    private void sleepQuietly(final long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            log.warn("보상 정산 재시도 대기 중 인터럽트 발생");
        }
    }
}
