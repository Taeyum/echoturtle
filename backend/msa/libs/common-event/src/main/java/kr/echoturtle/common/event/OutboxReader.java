package kr.echoturtle.common.event;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 미발행 Outbox 레코드를 읽기 전용 트랜잭션으로 조회하는 컴포넌트.
 *
 * <p>{@link PollingOutboxRelay}의 조회 책임을 분리하여 self-invocation 문제를 방지한다.
 * 이 Bean 은 읽기 전용 트랜잭션만 보유한다.
 * 쓰기 트랜잭션이 필요한 경우 {@link OutboxPublishedMarker}를 사용한다.</p>
 *
 * <p><b>outbox_events schema</b>: 본 라이브러리는 {@code outbox_events} 테이블 schema 를 가정한다.
 * 각 서비스의 Flyway migration 으로 schema 를 적용해야 한다.</p>
 *
 * @since 2026-05-10
 */
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OutboxReader {

    private final OutboxRepository outboxRepository;

    /**
     * 미발행 Outbox 레코드를 chunk 단위로 조회한다.
     *
     * <p>생성 시각 오름차순으로 최대 {@link PollingOutboxRelay#CHUNK_SIZE}건을 반환한다.
     * 미발행 레코드가 없으면 빈 리스트를 반환한다.</p>
     *
     * @return 미발행 {@link OutboxEntity} 목록 (없으면 빈 리스트)
     */
    public List<OutboxEntity> findUnpublishedChunk() {
        return this.outboxRepository.findUnpublished(
                PageRequest.of(0, PollingOutboxRelay.CHUNK_SIZE));
    }
}
