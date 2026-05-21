package kr.echoturtle.common.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 도메인 트랜잭션 안에서 Outbox 레코드를 저장하는 발행자.
 *
 * <p>Kafka 직접 발행을 수행하지 않는다. 도메인 트랜잭션과 동일한 DB 트랜잭션에 참여하여
 * {@link OutboxEntity}를 원자적으로 삽입한다.
 * 실제 Kafka 발행은 {@link PollingOutboxRelay}가 별도 사이클에서 처리한다.</p>
 *
 * <p>이 Bean은 {@code MANDATORY} 전파 전략을 사용한다.
 * 호출자가 트랜잭션 없이 호출하면 즉시 {@link org.springframework.transaction.IllegalTransactionStateException}이 발생한다.
 * 데이터 불일치 위험보다 fail-fast 를 우선하는 의도적 설계다.</p>
 *
 * <p><b>at-least-once 보장</b>: 본 라이브러리는 at-least-once 발행만 보장한다.
 * Consumer 는 CloudEvent {@code id} 기반 idempotency 를 반드시 구현해야 한다.</p>
 *
 * <p><b>traceparent / correlation_id</b>: W3C Trace Context 와 application correlation id 를 캡처하여
 * {@link OutboxEntity}에 저장한다. {@link PollingOutboxRelay}가 Kafka 발행 시 헤더를 복원하여
 * consumer 측 분산 추적 컨텍스트 전파를 지원한다. 두 값 모두 null 허용이다.</p>
 *
 * <p><b>topic / eventType 분리 오버로드</b>: {@link #publish(String, String, String, CloudEventEnvelope, String, String, String)}
 * 는 Kafka topic 과 CloudEvents {@code ce_type} 을 독립적으로 지정한다.
 * 기존 6인자 {@link #publish(String, String, CloudEventEnvelope, String, String, String)} 는
 * {@code envelope.type()} 을 topic 으로 사용하는 legacy 동작을 유지한다.</p>
 *
 * @since 2026-05-10
 */
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /**
     * topic 과 CloudEvents ce_type 을 분리하여 Outbox 테이블에 삽입한다.
     *
     * <p><b>전제 조건</b>: 호출자가 도메인 변경 트랜잭션 안에서 본 메서드를 호출해야 한다.
     * 호출자가 트랜잭션 밖에서 호출하면 {@link org.springframework.transaction.IllegalTransactionStateException}이 발생한다.
     * 이는 데이터 불일치보다 fail-fast 를 우선하는 의도적 설계다.</p>
     *
     * <p>{@code topic} 은 {@link PollingOutboxRelay} 가 ProducerRecord 생성 시 사용하는 Kafka 토픽이며,
     * {@code envelope.type()} 은 {@code ce_type} 헤더에 독립적으로 부착된다.
     * 같은 토픽 안에서 여러 이벤트 유형을 구별해야 하는 경우 이 오버로드를 사용한다.</p>
     *
     * <p>페이로드 직렬화 실패 시 {@link IllegalArgumentException}을 던져 트랜잭션을 롤백시킨다.</p>
     *
     * @param aggregateType  Aggregate 타입 이름 (예: "User", "Raid")
     * @param aggregateId    Aggregate 루트 식별자 (UUIDv7 문자열)
     * @param topic          Kafka ProducerRecord 대상 토픽 이름
     * @param envelope       직렬화할 {@link CloudEventEnvelope} 인스턴스 (envelope.type() 이 ce_type 으로 사용됨)
     * @param partitionKey   Kafka 파티션 결정용 키
     * @param traceparent    W3C Trace Context 값 (null 허용)
     * @param correlationId  Application correlation id (null 허용)
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @throws IllegalArgumentException 페이로드 JSON 직렬화에 실패한 경우
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(
            String aggregateType,
            String aggregateId,
            String topic,
            CloudEventEnvelope envelope,
            String partitionKey,
            String traceparent,
            String correlationId
    ) {
        String payload = serializeEnvelope(envelope);
        OutboxEntity outboxEntity = OutboxEntity.create(
                aggregateType,
                aggregateId,
                topic,
                envelope.type(),
                payload,
                partitionKey,
                traceparent,
                correlationId,
                this.clock
        );
        this.outboxRepository.save(outboxEntity);
    }

    /**
     * CloudEventEnvelope를 JSON으로 직렬화하여 Outbox 테이블에 삽입한다.
     *
     * <p><b>legacy 오버로드</b>: {@code envelope.type()} 을 Kafka topic 으로 사용한다.
     * topic 과 CloudEvents {@code ce_type} 이 동일한 값이어도 되는 경우에만 사용한다.
     * topic 과 {@code ce_type} 을 분리해야 하는 경우
     * {@link #publish(String, String, String, CloudEventEnvelope, String, String, String)} 를 사용한다.</p>
     *
     * <p><b>전제 조건</b>: 호출자가 도메인 변경 트랜잭션 안에서 본 메서드를 호출해야 한다.
     * 호출자가 트랜잭션 밖에서 호출하면 {@link org.springframework.transaction.IllegalTransactionStateException}이 발생한다.
     * 이는 데이터 불일치보다 fail-fast 를 우선하는 의도적 설계다.</p>
     *
     * <p>페이로드 직렬화 실패 시 {@link IllegalArgumentException}을 던져 트랜잭션을 롤백시킨다.</p>
     *
     * @param aggregateType  Aggregate 타입 이름 (예: "User", "Raid")
     * @param aggregateId    Aggregate 루트 식별자 (UUIDv7 문자열)
     * @param envelope       직렬화할 {@link CloudEventEnvelope} 인스턴스
     * @param partitionKey   Kafka 파티션 결정용 키
     * @param traceparent    W3C Trace Context 값 (null 허용)
     * @param correlationId  Application correlation id (null 허용)
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션이 없는 경우
     * @throws IllegalArgumentException 페이로드 JSON 직렬화에 실패한 경우
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(
            String aggregateType,
            String aggregateId,
            CloudEventEnvelope envelope,
            String partitionKey,
            String traceparent,
            String correlationId
    ) {
        this.publish(aggregateType, aggregateId, envelope.type(), envelope, partitionKey, traceparent, correlationId);
    }

    private String serializeEnvelope(CloudEventEnvelope envelope) {
        try {
            return this.objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(
                    "CloudEventEnvelope 직렬화 실패: type=" + envelope.type(), e
            );
        }
    }
}
