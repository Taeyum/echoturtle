package kr.echoturtle.robotcollection.infrastructure.kafka;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.robotcollection.domain.CollectionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 수거 이벤트 Outbox 발행자 — 수거 이벤트 발생 시 Outbox 테이블에 원자적으로 삽입한다.
 *
 * <p>Kafka 직접 발행을 수행하지 않는다.
 * 도메인 트랜잭션과 동일한 DB 트랜잭션에 참여하여 {@code outbox_events} 를 원자적으로 삽입한다.
 * 실제 Kafka 발행은 {@code PollingOutboxRelay} 가 별도 사이클에서 처리한다.</p>
 *
 * <p><b>호출 전제 조건</b>: 본 클래스의 메서드는 반드시 활성 DB 트랜잭션 안에서 호출해야 한다.
 * 트랜잭션 밖에서 호출하면 {@link org.springframework.transaction.IllegalTransactionStateException} 이 발생한다.
 * 이는 {@link OutboxPublisher} 의 {@code MANDATORY} 전파 정책에 의한 의도적 설계다.</p>
 *
 * <p>Producer 토픽: {@code turtle.collection.recorded.v1} (수거 기록 이벤트)</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBean(OutboxPublisher.class)
public class RobotCollectionEventPublisher {

    /** CloudEvents source URI — robot-collection-service 식별자. */
    public static final String CE_SOURCE = "/turtle/robot-collection-service";

    /** 수거 기록 이벤트 CloudEvents type. */
    public static final String CE_TYPE_COLLECTION_RECORDED = "turtle.collection.recorded.v1";

    private final OutboxPublisher outboxPublisher;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 수거 이벤트 발행 요청을 Outbox 테이블에 삽입한다.
     *
     * <p>수거 이벤트 Entity 를 CloudEvents 1.0 형식으로 직렬화하여 {@code outbox_events} 에 저장한다.
     * 실제 Kafka 발행은 {@code PollingOutboxRelay} 가 after-commit 또는 polling 으로 수행한다.</p>
     *
     * <p><b>호출 전제 조건</b>: 활성 DB 트랜잭션 안에서만 호출한다. ({@code @Transactional} 메서드 내부)</p>
     *
     * @param event 발행할 수거 이벤트 (not null)
     * @throws org.springframework.transaction.IllegalTransactionStateException 트랜잭션 없이 호출 시
     * @since 2026-05-12
     */
    public void publishCollectionRecorded(final CollectionEvent event) {
        final String eventId = this.uuidV7Generator.next().toString();
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                CE_SOURCE,
                CE_TYPE_COLLECTION_RECORDED,
                OffsetDateTime.now(),
                CollectionRecordedPayload.from(event)
        );

        this.outboxPublisher.publish(
                "CollectionEvent",
                event.getId().toString(),
                TurtleTopics.COLLECTION_RECORDED_V1,
                envelope,
                event.getId().toString(),
                null,
                null
        );

        log.debug("수거 이벤트 Outbox INSERT — eventId={}, collectionId={}", eventId, event.getId());
    }

    /**
     * 수거 기록 이벤트 Kafka 페이로드.
     *
     * <p>engagement-service 의 raid trash summary projection consumer 가
     * {@code raidId} + {@code trashType} 조합으로 집계한다.
     * {@code raidId} 가 null 인 경우 레이드 외 수거이므로 consumer 측에서 skip 처리한다.</p>
     *
     * @param collectionId  수거 이벤트 UUID
     * @param raidId        연관 레이드 UUID. 레이드 외 수거 시 null
     * @param source        수거 출처 (ROBOT_AUTO 단일)
     * @param trashType     쓰레기 유형
     * @param count         수거 개수
     * @param weightG       수거 무게(그램). 측정값 없으면 null
     * @param collectedAt   수거 발생 시각 (UTC)
     * @since 2026-05-12
     */
    public record CollectionRecordedPayload(
            String collectionId,
            UUID raidId,
            String source,
            String trashType,
            Integer count,
            Integer weightG,
            OffsetDateTime collectedAt
    ) {

        /**
         * {@link CollectionEvent} 로부터 페이로드를 생성한다.
         *
         * @param event 수거 이벤트 Entity (not null)
         * @return 페이로드 인스턴스
         */
        public static CollectionRecordedPayload from(final CollectionEvent event) {
            return new CollectionRecordedPayload(
                    event.getId().toString(),
                    event.getRaidId(),
                    event.getSource().name(),
                    event.getTrashType().name(),
                    event.getCount(),
                    event.getWeightG(),
                    event.getCollectedAt()
            );
        }
    }
}
