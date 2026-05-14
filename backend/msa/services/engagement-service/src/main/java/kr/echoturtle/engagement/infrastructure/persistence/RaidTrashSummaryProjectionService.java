package kr.echoturtle.engagement.infrastructure.persistence;

import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.engagement.domain.TrashType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 수거 이벤트를 raid trash summary projection 에 반영한다.
 *
 * <p>Kafka listener 는 header/payload 검증과 offset ack 책임만 담당하고,
 * 실제 DB UPSERT 는 본 서비스의 트랜잭션 경계를 통해 수행한다.
 * 서비스 메서드가 정상 반환된 뒤 listener 가 ack 하므로 DB commit 이후 offset commit 순서를 보장한다.</p>
 *
 * @since 2026-05-13
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RaidTrashSummaryProjectionService {

    private final RaidTrashSummaryRepository raidTrashSummaryRepository;
    private final MeterRegistry meterRegistry;

    /**
     * 지정 (raidId, trashType) 쌍의 집계 count 를 delta 만큼 증가시킨다.
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @param delta     증가시킬 수거 개수
     * @since 2026-05-13
     */
    @Transactional(timeout = 30)
    public void apply(final UUID raidId, final TrashType trashType, final int delta) {
        this.raidTrashSummaryRepository.upsertIncrement(raidId, trashType.name(), delta);
    }

    /**
     * projection 반영 실패를 metric 과 error log 로 기록한다.
     *
     * <p>statement 실행 실패뿐 아니라 transaction commit 실패도 listener 쪽 catch 에서
     * 이 메서드로 기록한 뒤 예외를 다시 전파한다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류
     * @param delta     증가시키려던 수거 개수
     * @param cause     실패 원인
     * @since 2026-05-13
     */
    public void recordFailure(
            final UUID raidId,
            final TrashType trashType,
            final int delta,
            final RuntimeException cause
    ) {
        this.meterRegistry.counter(
                "engagement.raid_trash_summary.projection.failure.count",
                "trashType", trashType.name()
        ).increment();
        log.error("raid_trash_summary UPSERT 실패 — Kafka 재시도 위임: raidId={}, trashType={}, delta={}",
                raidId, trashType, delta, cause);
    }
}
