package kr.echoturtle.common.event;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Clock;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

/**
 * Transactional Outbox 패턴의 메시지 저장 Entity.
 *
 * <p>도메인 트랜잭션 내에서 메시지를 {@code outbox_events} 테이블에 원자적으로 기록한다.
 * {@link PollingOutboxRelay}가 미발행 레코드를 주기적으로 조회하여 Kafka로 발행한다.</p>
 *
 * <p>JPA batch insert를 지원하기 위해 ID 생성 전략으로 {@link GenerationType#SEQUENCE}를 사용한다.
 * IDENTITY 전략은 batch insert를 비활성화하므로 사용을 금지한다.
 * {@code id} 타입은 {@link Long} (SEQUENCE) 이며 UUID 가 아니다.</p>
 *
 * <p>동시 폴링 충돌을 감지하기 위해 {@code @Version} Optimistic Lock을 적용한다.
 * {@code @Version} 은 DB update 충돌만 감지할 뿐, Kafka 중복 발행을 방지하지 않는다.
 * Consumer 는 CloudEvent {@code id} 기반 idempotency 를 반드시 구현해야 한다.</p>
 *
 * <p><b>topic / eventType 분리</b>: {@code topic} 은 Kafka ProducerRecord 가 발행될 대상 토픽이고,
 * {@code eventType} 은 CloudEvents {@code ce_type} 헤더에 담기는 이벤트 유형 식별자다.
 * 두 값은 독립적으로 관리되며, 동일한 토픽 안에서 여러 이벤트 유형을 분기할 수 있다.</p>
 *
 * <p><b>outbox_events schema 책임</b>: 본 라이브러리는 {@code outbox_events} 테이블 schema 를 가정한다.
 * 각 서비스의 Flyway migration 으로 schema 를 적용해야 하며, 라이브러리가 schema 를 자동 생성하지 않는다.</p>
 *
 * @since 2026-05-10
 */
@Getter
@NoArgsConstructor(access = PROTECTED)
@Entity
@Table(name = "outbox_events")
public class OutboxEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "outbox_seq")
    @SequenceGenerator(name = "outbox_seq", sequenceName = "outbox_events_id_seq", allocationSize = 50)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    /**
     * Aggregate 타입 이름 (예: "User", "Raid").
     */
    @Column(name = "aggregate_type", nullable = false, length = 100)
    private String aggregateType;

    /**
     * Aggregate 루트 식별자 (UUIDv7 문자열).
     */
    @Column(name = "aggregate_id", nullable = false, length = 36)
    private String aggregateId;

    /**
     * Kafka 발행 대상 토픽 이름 (예: "turtle.raid.lifecycle.v1").
     *
     * <p>{@code eventType} 과 독립적으로 관리된다. {@link PollingOutboxRelay} 가
     * ProducerRecord 생성 시 이 값을 topic 으로 사용한다.</p>
     */
    @Column(name = "topic", nullable = false, length = 200)
    private String topic;

    /**
     * CloudEvents {@code ce_type} 헤더 값 (예: "turtle.raid.created.v1").
     *
     * <p>동일 토픽 안에서 이벤트 유형을 분기하기 위한 식별자다.
     * {@code topic} 과 의미가 분리되어 consumer 가 같은 토픽 내 서로 다른 이벤트를 구별할 수 있다.</p>
     */
    @Column(name = "event_type", nullable = false, length = 200)
    private String eventType;

    /**
     * CloudEventEnvelope 직렬화 페이로드 (JSON 문자열).
     */
    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

    /**
     * Kafka 파티션 결정용 키 (일반적으로 aggregateId와 동일).
     */
    @Column(name = "partition_key", nullable = false, length = 36)
    private String partitionKey;

    /**
     * Outbox 레코드 생성 시각.
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * Kafka 발행 완료 시각 — 미발행 상태이면 {@code null}.
     */
    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    /**
     * Optimistic Lock 버전 — 동시 폴링 충돌 감지.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** W3C Trace Context (분산 추적 전파). */
    @Column(name = "traceparent", length = 64)
    private String traceparent;

    /** Application correlation id (HTTP X-Correlation-Id 등). */
    @Column(name = "correlation_id", length = 64)
    private String correlationId;

    /**
     * 새 Outbox 레코드를 생성한다.
     *
     * <p>{@code createdAt} 은 {@link Clock} 으로 결정되어 테스트에서 고정 시각 검증이 가능하다.</p>
     *
     * <p>{@code topic} 은 Kafka ProducerRecord 의 대상 토픽이며, {@code eventType} 은
     * CloudEvents {@code ce_type} 헤더 값이다. 두 값은 독립적으로 지정해야 한다.</p>
     *
     * @param aggregateType  Aggregate 타입 이름
     * @param aggregateId    Aggregate 루트 식별자
     * @param topic          Kafka 발행 대상 토픽 이름
     * @param eventType      CloudEvents {@code ce_type} 이벤트 유형 식별자
     * @param payload        CloudEventEnvelope JSON 페이로드
     * @param partitionKey   Kafka 파티션 키
     * @param traceparent    W3C Trace Context 값 (null 허용)
     * @param correlationId  Application correlation id (null 허용)
     * @param clock          {@code createdAt} 시각 결정용 {@link Clock}
     * @return 생성된 {@link OutboxEntity} 인스턴스
     */
    public static OutboxEntity create(
            String aggregateType,
            String aggregateId,
            String topic,
            String eventType,
            String payload,
            String partitionKey,
            String traceparent,
            String correlationId,
            Clock clock
    ) {
        OutboxEntity entity = new OutboxEntity();
        entity.aggregateType = aggregateType;
        entity.aggregateId = aggregateId;
        entity.topic = topic;
        entity.eventType = eventType;
        entity.payload = payload;
        entity.partitionKey = partitionKey;
        entity.createdAt = OffsetDateTime.now(clock);
        entity.traceparent = traceparent;
        entity.correlationId = correlationId;
        return entity;
    }

    /**
     * Kafka 발행 완료를 기록한다.
     *
     * <p>직접 호출은 단위 테스트 한정으로 사용한다.
     * 프로덕션 코드에서는 conditional update({@link OutboxRepository#markPublishedIfUnpublished})를
     * 사용하는 {@link OutboxPublishedMarker}를 통해 호출하는 것을 권장한다.</p>
     *
     * @param publishedAt 발행 완료 시각
     */
    public void markPublished(OffsetDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    /**
     * 미발행 상태인지 확인한다.
     *
     * @return {@code publishedAt}이 null이면 {@code true}
     */
    public boolean isUnpublished() {
        return this.publishedAt == null;
    }
}
