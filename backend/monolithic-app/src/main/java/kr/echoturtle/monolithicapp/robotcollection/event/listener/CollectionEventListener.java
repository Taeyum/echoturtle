package kr.echoturtle.monolithicapp.robotcollection.event.listener;

import kr.echoturtle.monolithicapp.robotcollection.event.CollectionRecordedEvent;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 수거 이벤트 리스너 — 히트맵 타일 카운트를 원자적으로 증분한다.
 *
 * <p>{@link CollectionRecordedEvent}를 {@code AFTER_COMMIT} 단계에서 비동기로 수신하여
 * {@link HeatmapRepository#upsertIncrementCount} PostgreSQL UPSERT로 동시 수거 이벤트의
 * lost update 없이 안전하게 카운트를 증가시킨다.</p>
 *
 * <p>트랜잭션: {@code @Async} + {@code AFTER_COMMIT} 조합으로 원래 트랜잭션이 이미 커밋된 상태다.
 * Spring은 이 경우 {@code @TransactionalEventListener} 메서드의 {@code @Transactional}이 반드시
 * {@code REQUIRES_NEW} 또는 {@code NOT_SUPPORTED} 전파를 명시하도록 강제한다. UPSERT {@code @Modifying}
 * 실행을 위한 새 트랜잭션이 필요하므로 {@code REQUIRES_NEW}로 선언한다.</p>
 *
 * @since 2026-04-24
 */
@Component
@RequiredArgsConstructor
@Slf4j
class CollectionEventListener {

    private final HeatmapRepository heatmapRepository;

    /**
     * 수거 이벤트 저장 후 히트맵 타일 카운트를 증분한다.
     *
     * <p>{@code raidId}가 null인 경우(레이드 외 수거) {@code upsertIncrementCount}의 {@code raidId}
     * 파라미터에 null이 전달된다. DDL 제약에서 {@code raid_id}가 nullable이면 허용되고, 그렇지 않으면
     * DB 예외가 발생한다. 발생 시 로그로 기록하고 히트맵 갱신을 SKIP한다.</p>
     *
     * @param event 수거 기록 이벤트
     * @since 2026-04-24
     */
    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(final CollectionRecordedEvent event) {
        if (event.raidId() == null) {
            log.debug("CollectionEventListener — raidId null, 히트맵 갱신 SKIP. collectionEventId={}",
                    event.collectionEventId());
            return;
        }
        try {
            this.heatmapRepository.upsertIncrementCount(
                    event.tileId(),
                    event.tileDay(),
                    event.raidId(),
                    event.trashType(),
                    event.delta(),
                    event.tileLat(),
                    event.tileLng(),
                    event.density()
            );
            log.debug("히트맵 타일 증분 완료 — tileId={}, raidId={}, trashType={}, delta={}",
                    event.tileId(), event.raidId(), event.trashType(), event.delta());
        } catch (Exception e) {
            log.error("히트맵 타일 증분 실패 — collectionEventId={}, tileId={}, raidId={}",
                    event.collectionEventId(), event.tileId(), event.raidId(), e);
        }
    }
}
