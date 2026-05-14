package kr.echoturtle.monolithicapp.engagement.infrastructure.listener;

import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidTrashSummaryRepository;
import kr.echoturtle.monolithicapp.robotcollection.event.CollectionRecordedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 레이드별 쓰레기 집계 projection 리스너.
 *
 * <p>{@link CollectionRecordedEvent}를 {@code AFTER_COMMIT} 단계에서 비동기로 수신하여
 * {@code raid_trash_summary} 테이블에 쓰레기 유형별 수거 개수를 원자적으로 증분한다.</p>
 *
 * <p>트랜잭션: {@code @Async} + {@code AFTER_COMMIT} 조합이므로 원래 트랜잭션은 이미 커밋 완료 상태다.
 * {@code REQUIRES_NEW}로 새 트랜잭션을 열어 원본 트랜잭션과 projection 갱신을 격리한다.</p>
 *
 * <p>기존 {@link kr.echoturtle.monolithicapp.robotcollection.event.listener.CollectionEventListener}와
 * 동일한 이벤트를 수신한다. 이벤트 중복 발행 없이 두 리스너가 각자의 projection을 갱신한다.</p>
 *
 * @since 2026-05-13
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RaidTrashSummaryListener {

    private final RaidTrashSummaryRepository raidTrashSummaryRepository;
    private final MeterRegistry meterRegistry;

    /**
     * 수거 이벤트 저장 후 레이드별 쓰레기 집계를 증분한다.
     *
     * <p>{@code raidId}가 null이면 레이드 외 수거이므로 projection 갱신을 SKIP한다.</p>
     *
     * @param event 수거 기록 이벤트
     * @since 2026-05-13
     */
    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(final CollectionRecordedEvent event) {
        if (event.raidId() == null) {
            log.debug("RaidTrashSummaryListener — raidId null, 집계 갱신 SKIP. collectionEventId={}",
                    event.collectionEventId());
            return;
        }
        if (event.delta() <= 0) {
            log.warn("RaidTrashSummaryListener — delta가 0 이하라 집계 갱신 SKIP. collectionEventId={}, raidId={}, "
                            + "trashType={}, delta={}",
                    event.collectionEventId(), event.raidId(), event.trashType(), event.delta());
            return;
        }
        try {
            this.raidTrashSummaryRepository.upsertIncrement(event.raidId(), event.trashType(), event.delta());
            log.debug("레이드 쓰레기 집계 증분 완료 — raidId={}, trashType={}, delta={}",
                    event.raidId(), event.trashType(), event.delta());
        } catch (Exception e) {
            this.meterRegistry.counter(
                    "engagement.raid_trash_summary.projection.failure.count",
                    "trashType", event.trashType()
            ).increment();
            log.error("레이드 쓰레기 집계 증분 실패 — collectionEventId={}, raidId={}, trashType={}, delta={}",
                    event.collectionEventId(), event.raidId(), event.trashType(), event.delta(), e);
        }
    }
}
