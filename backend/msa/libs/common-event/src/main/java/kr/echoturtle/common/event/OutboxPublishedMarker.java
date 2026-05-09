package kr.echoturtle.common.event;

import java.time.Clock;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

/**
 * Outbox 레코드의 발행 완료를 DB에 기록하는 컴포넌트.
 *
 * <p>{@link PollingOutboxRelay}의 쓰기 트랜잭션 책임을 분리하여 self-invocation 문제를 방지한다.
 * conditional update({@link OutboxRepository#markPublishedIfUnpublished})를 사용하여
 * idempotent 처리 + multi-pod optimistic lock 충돌을 회피한다.</p>
 *
 * <p><b>at-least-once 결과</b>: Kafka 발행 성공 후 이 Bean 의 mark 가 실패하면 다음 사이클에서 중복 발행이
 * 발생한다. Consumer 는 CloudEvent {@code id} 기반 idempotency 를 반드시 구현해야 한다.</p>
 *
 * <p><b>Clock 주입</b>: {@code publishedAt} 시각 결정에 {@link Clock}를 주입받아 테스트에서 고정 시각 검증이
 * 가능하다. 각 서비스가 {@link Clock} 빈을 등록할 책임이 있다 (예: {@code Clock.systemUTC()}).</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OutboxPublishedMarker {

    private final OutboxRepository outboxRepository;
    private final Clock clock;

    /**
     * 지정한 Outbox 레코드의 발행 완료 시각을 기록한다.
     *
     * <p>conditional update 로 이미 published 인 row 또는 존재하지 않는 id 는 no-op 으로 처리한다.
     * update count 가 0 인 경우 idempotent no-op 으로 간주하며 예외를 던지지 않는다.</p>
     *
     * @param outboxId 발행 완료를 기록할 {@link OutboxEntity} id (SEQUENCE Long)
     */
    @Transactional
    public void markAsPublished(Long outboxId) {
        int updated = this.outboxRepository.markPublishedIfUnpublished(
                outboxId, OffsetDateTime.now(this.clock));
        if (updated == 0) {
            // 이미 published 또는 row 없음 — idempotent no-op
            log.debug("Outbox row 이미 published 또는 미존재: id={}", outboxId);
        }
    }
}
