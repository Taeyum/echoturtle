package kr.echoturtle.common.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Outbox 테이블을 주기적으로 폴링하여 Kafka에 메시지를 발행하는 릴레이 오케스트레이터.
 *
 * <p>Phase 1 기본 구현으로, 고정 주기({@code 5000ms}) 폴링 방식을 사용한다.
 * 미발행 레코드를 chunk 단위({@value #CHUNK_SIZE}건)로 조회하여 Kafka에 발행하고,
 * 발행 성공 시 {@link OutboxPublishedMarker}를 통해 {@code published_at}을 기록한다.</p>
 *
 * <p><b>트랜잭션 설계</b>: 이 클래스에는 {@code @Transactional} 이 없다.
 * DB 조회({@link OutboxReader})와 DB 갱신({@link OutboxPublishedMarker})이 각각 별도 Bean 에서
 * 독립 트랜잭션으로 실행된다. {@code relay()} 메서드에 {@code @Transactional} 를 절대 추가하지 않는다.</p>
 *
 * <p><b>at-least-once 보장</b>: 본 라이브러리는 Transactional Outbox 패턴의 at-least-once 발행만 보장한다.
 * Consumer 는 CloudEvent {@code id} 기반 idempotency 를 반드시 구현해야 한다.</p>
 *
 * <p><b>TimeoutException 의미</b>: Kafka send 의 {@link TimeoutException} 은 발행 실패 확정이 아니라
 * "성공 미관측" 을 의미한다. broker 가 ack 를 보내려는 순간 timeout 이 발생할 수 있으며,
 * 이 경우 다음 사이클 재시도로 consumer 측 중복 수신이 발생한다 (정상 at-least-once 결과).</p>
 *
 * <p><b>DB mark 실패</b>: Kafka 발행 성공 후 DB mark 실패 시 다음 사이클에서 중복 발행이 발생한다.
 * 이는 at-least-once 의 정상적인 결과이며, consumer idempotency 로 처리해야 한다.</p>
 *
 * <p><b>InterruptedException</b>: {@link InterruptedException} 발생 시 interrupt flag 를 즉시 복구하고
 * relay loop 를 중단한다. JVM shutdown / {@code @Scheduled} cancellation 신호를 무시하지 않도록 한다.</p>
 *
 * <p><b>outbox_events schema</b>: 본 라이브러리는 {@code outbox_events} 테이블 schema 를 가정한다.
 * 각 서비스의 Flyway migration 으로 schema 를 적용해야 하며, 라이브러리가 schema 를 자동 생성하지 않는다.</p>
 *
 * <p><b>ShedLock 전제 조건</b>: 본 클래스는 {@link net.javacrumbs.shedlock.core.LockProvider} 빈이
 * 등록되어 있어야 {@code @SchedulerLock} 이 동작한다. {@link LockProvider} 가 없으면 어노테이션이 무시되어
 * multi-pod 환경에서 중복 발행 방어가 무효화된다.
 * {@code echoturtle.common.infra.scheduling.enabled=true} + DataSource 기반 LockProvider 활성화 필요.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@RequiredArgsConstructor
public class PollingOutboxRelay {

    /**
     * 1회 폴링 시 처리하는 최대 레코드 수.
     *
     * <p>트랜잭션 관리 규칙(단일 트랜잭션 1,000건 미만)을 준수한다.</p>
     */
    static final int CHUNK_SIZE = 100;

    /**
     * Kafka send ack 대기 최대 시간(초).
     */
    static final long KAFKA_SEND_TIMEOUT_SECONDS = 5;

    private final OutboxReader outboxReader;
    private final OutboxPublishedMarker publishedMarker;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 미발행 Outbox 레코드를 조회하여 Kafka에 발행한다.
     *
     * <p>고정 주기({@code echoturtle.event.outbox.fixed-delay}, 기본 5000ms)로 실행되며,
     * chunk({@value #CHUNK_SIZE}건) 단위로 처리한다.
     * {@link OutboxReader}로 조회하고 각 레코드를 {@link #publishSingle(OutboxEntity)}로 처리한다.
     * {@link InterruptedException} 발생 시 loop 를 즉시 중단하여 JVM shutdown 신호에 응답한다.</p>
     *
     * <p>이 메서드에는 {@code @Transactional} 이 없다. DB 작업 전용 Bean 에만 트랜잭션을 선언한다.</p>
     *
     * <p>{@code @SchedulerLock} 으로 multi-pod 환경에서 한 번에 하나의 pod 만 실행된다.
     * {@link net.javacrumbs.shedlock.core.LockProvider} 빈이 없으면 어노테이션이 무시된다.</p>
     */
    @Scheduled(fixedDelayString = "${echoturtle.event.outbox.fixed-delay:5000}")
    @SchedulerLock(name = "commonEventOutboxRelay", lockAtMostFor = "PT30S", lockAtLeastFor = "PT1S")
    public void relay() {
        List<OutboxEntity> candidates = this.outboxReader.findUnpublishedChunk();
        if (candidates.isEmpty()) {
            return;
        }

        log.debug("Outbox 폴링: 미발행 레코드 {}건 처리 시작", candidates.size());

        for (OutboxEntity outbox : candidates) {
            if (!publishSingle(outbox)) {
                log.info("Outbox 폴링 중단 (interrupt)");
                return;
            }
        }
    }

    /**
     * 단일 Outbox 레코드를 Kafka에 발행하고 발행 완료를 기록한다.
     *
     * <p>Kafka send try 와 marker try 를 분리하여 "Kafka 자체 실패" 와 "DB mark 실패로 인한 중복 가능" 을
     * 운영 로그에서 구분할 수 있도록 한다.</p>
     *
     * <p>ProducerRecord 에 다음 5 header 를 부착한다:
     * <ul>
     *   <li>{@code traceparent} / {@code correlation_id} — 분산 추적 컨텍스트 (OutboxEntity 컬럼에서 복원)</li>
     *   <li>{@code ce_id} / {@code ce_source} — CloudEvents Kafka Binding 1.0 envelope payload 에서 parse</li>
     *   <li>{@code ce_type} — {@link OutboxEntity#getEventType()} 직접 사용 (Kafka topic 과 독립된 이벤트 유형 식별자)</li>
     * </ul>
     * ProducerRecord 의 topic 은 {@link OutboxEntity#getTopic()} 에서 결정되며,
     * {@code ce_type} 헤더는 {@link OutboxEntity#getEventType()} 에서 독립적으로 결정된다.
     * {@code ce_*} header 는 downstream consumer 가 {@code @Header("ce_source")} required 검증을 수행할 때
     * message-conversion 단계에서 실패하지 않도록 하는 contract 정합 요건이다. payload 가 envelope JSON
     * 형식이 아니거나 {@code source} / {@code id} 필드가 누락된 경우 graceful 하게 skip + WARN 로그.</p>
     *
     * @param outbox 발행할 {@link OutboxEntity}
     * @return interrupt 가 발생하지 않은 경우 {@code true} (다음 row 처리 가능),
     *         interrupt 가 발생한 경우 {@code false} (loop 중단 신호)
     */
    private boolean publishSingle(OutboxEntity outbox) {
        final String topic = outbox.getTopic();
        final String eventType = outbox.getEventType();
        // ── 1단계: Kafka 발행 (실패 / 성공 미관측 / 동기 예외 모두 catch)
        try {
            ProducerRecord<String, String> record = new ProducerRecord<>(
                    topic, outbox.getPartitionKey(), outbox.getPayload());
            if (outbox.getTraceparent() != null) {
                record.headers().add("traceparent",
                        outbox.getTraceparent().getBytes(StandardCharsets.UTF_8));
            }
            if (outbox.getCorrelationId() != null) {
                record.headers().add("correlation_id",
                        outbox.getCorrelationId().getBytes(StandardCharsets.UTF_8));
            }
            attachCloudEventHeaders(record, outbox);
            this.kafkaTemplate.send(record).get(KAFKA_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();                              // interrupt flag 복구
            log.warn("Outbox 발행 중 interrupt: id={}, topic={}, type={}",
                    outbox.getId(), topic, eventType, e);
            return false;                                                    // loop 중단 신호
        } catch (ExecutionException | TimeoutException e) {
            // future 비동기 실패 또는 ack 미관측 — 다음 사이클 재시도 (at-least-once)
            log.warn("Outbox 발행 실패 또는 성공 미관측: id={}, topic={}, type={}",
                    outbox.getId(), topic, eventType, e);
            return true;
        } catch (RuntimeException e) {
            // synchronous Kafka exception (metadata fetch / serialization /
            // buffer exhaustion / producer closed / CancellationException 등)
            log.warn("Outbox 발행 요청 실패: id={}, topic={}, type={}",
                    outbox.getId(), topic, eventType, e);
            return true;
        }

        // ── 2단계: marker 호출 (Kafka send 와 분리된 try)
        try {
            this.publishedMarker.markAsPublished(outbox.getId());
        } catch (DataAccessException e) {
            // Kafka 에는 발행 성공 / DB mark 실패 → 다음 사이클에서 중복 발행 가능 (at-least-once)
            // DataAccessException 은 ObjectOptimisticLockingFailureException 을 포함한다
            log.warn("Outbox 발행은 성공했으나 published mark 실패. 다음 사이클 중복 발행 가능: "
                    + "id={}, topic={}, type={}", outbox.getId(), topic, eventType, e);
        }
        return true;
    }

    /**
     * CloudEvents Kafka Binding 1.0 의 {@code ce_id} / {@code ce_source} / {@code ce_type} header 를
     * ProducerRecord 에 부착한다.
     *
     * <p>{@code ce_type} 은 {@link OutboxEntity#getEventType()} 를 직접 사용한다.
     * {@link OutboxEntity#getTopic()} 이 ProducerRecord topic 으로 이미 사용되었으므로,
     * {@code ce_type} 은 topic 과 독립적인 이벤트 유형 식별자다.</p>
     *
     * <p>{@code ce_id} / {@code ce_source} 는 OutboxEntity 가 별도 컬럼으로 보관하지 않으므로
     * payload 의 envelope JSON 을 parse 하여 추출한다.</p>
     *
     * <p>payload 가 envelope JSON 형식이 아니거나 필드가 누락된 경우 해당 header 만 skip 하며,
     * Kafka 발행 자체는 막지 않는다 (graceful degradation). 이는 outbox 가 envelope 형식 외 임의 payload 도
     * 수용 가능한 historical 동작과의 backward compatibility 를 유지하기 위함이다.</p>
     *
     * @param record 부착 대상 ProducerRecord
     * @param outbox 원본 OutboxEntity (eventType 은 ce_type, topic 은 ProducerRecord topic 으로 분리 사용됨)
     */
    private void attachCloudEventHeaders(ProducerRecord<String, String> record, OutboxEntity outbox) {
        if (outbox.getEventType() != null) {
            record.headers().add("ce_type", outbox.getEventType().getBytes(StandardCharsets.UTF_8));
        }
        if (outbox.getPayload() == null || outbox.getPayload().isBlank()) {
            return;
        }
        try {
            JsonNode envelope = this.objectMapper.readTree(outbox.getPayload());
            JsonNode source = envelope.get("source");
            if (source != null && source.isTextual()) {
                record.headers().add("ce_source", source.asText().getBytes(StandardCharsets.UTF_8));
            }
            JsonNode id = envelope.get("id");
            if (id != null && id.isTextual()) {
                record.headers().add("ce_id", id.asText().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            // payload 가 envelope 형식이 아니어도 발행 자체는 진행 — backward compatibility
            log.warn("Outbox payload 가 CloudEventEnvelope JSON 형식이 아님 (ce_id/ce_source header skip): "
                    + "id={}, type={}, error={}", outbox.getId(), outbox.getEventType(), e.getMessage());
        }
    }
}
