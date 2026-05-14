package kr.echoturtle.robotcollection.infrastructure.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.TurtleTopics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 수거 기록 이벤트 직접 발행 픽스처 컴포넌트.
 *
 * <p>local 프로파일 + {@code robot-collection.test-fixture.enabled=true} 조건에서만 활성화된다.
 * Outbox 패턴을 거치지 않고 {@link KafkaTemplate}으로 {@code turtle.collection.recorded.v1}
 * 토픽에 직접 발행하여 .http Phase C/D 의 trash-summary count 검증을 지원한다.</p>
 *
 * <p><b>운영 환경 격리</b>: {@code @Profile("local")} 과
 * {@code @ConditionalOnProperty} 이중 조건으로 dev/prod 에서 Bean 미생성을 보장한다.</p>
 *
 * @since 2026-05-14
 */
@Slf4j
@Component
@Profile("local")
@ConditionalOnProperty(name = "robot-collection.test-fixture.enabled", havingValue = "true")
public class CollectionRecordedFixturePublisher {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    private final KafkaTemplate<String, String> kafkaTemplate;

    /**
     * 컴포넌트를 생성한다.
     *
     * @param kafkaTemplate Kafka 발행에 사용할 {@link KafkaTemplate}
     */
    public CollectionRecordedFixturePublisher(final KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * 수거 기록 이벤트를 {@code turtle.collection.recorded.v1} 토픽에 직접 발행한다.
     *
     * <p>CloudEvents 1.0 봉투로 래핑하여 Kafka 에 발행한 뒤, 발행에 사용한
     * {@link CloudEventEnvelope} 객체를 그대로 반환한다. controller 가 객체를 받아
     * {@code @ResponseBody} 직렬화를 수행하므로 응답 Content-Type 이 application/json 으로 결정된다.</p>
     *
     * @param raidId     연관 레이드 UUID. null 허용
     * @param deviceId   로봇 디바이스 UUID (not null)
     * @param trashType  쓰레기 유형 문자열 (not null)
     * @param count      수거 개수
     * @param recordedAt 수거 발생 시각 (not null)
     * @return 발행된 CloudEvents 봉투
     * @throws IllegalStateException JSON 직렬화 실패 시
     * @since 2026-05-14
     */
    public CloudEventEnvelope publishDirect(
            final UUID raidId,
            final UUID deviceId,
            final String trashType,
            final int count,
            final OffsetDateTime recordedAt) {

        final String eventId = UUID.randomUUID().toString();
        final CollectionRecordedFixturePayload payload = new CollectionRecordedFixturePayload(
                UUID.randomUUID().toString(),
                raidId,
                "ROBOT_AUTO",
                trashType,
                count,
                null,
                recordedAt
        );

        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                RobotCollectionEventPublisher.CE_SOURCE,
                TurtleTopics.COLLECTION_RECORDED_V1,
                recordedAt,
                payload
        );

        final String json;
        try {
            json = MAPPER.writeValueAsString(envelope);
        } catch (final JsonProcessingException e) {
            throw new IllegalStateException("CloudEvent 직렬화 실패 — eventId=" + eventId, e);
        }

        this.kafkaTemplate.send(TurtleTopics.COLLECTION_RECORDED_V1, deviceId.toString(), json);
        this.kafkaTemplate.flush();
        log.info("test-fixture 수거 기록 이벤트 직접 발행 — eventId={}, topic={}, raidId={}, trashType={}",
                eventId, TurtleTopics.COLLECTION_RECORDED_V1, raidId, trashType);
        return envelope;
    }

    /**
     * 수거 기록 이벤트 픽스처 페이로드.
     *
     * <p>{@link kr.echoturtle.robotcollection.infrastructure.kafka.RobotCollectionEventPublisher.CollectionRecordedPayload}
     * 와 동일한 필드 구조를 가진다. 테스트 목적으로만 사용한다.</p>
     *
     * @param collectionId  수거 이벤트 UUID 문자열
     * @param raidId        연관 레이드 UUID. null 허용
     * @param source        수거 출처
     * @param trashType     쓰레기 유형
     * @param count         수거 개수
     * @param weightG       수거 무게(그램). null 허용
     * @param collectedAt   수거 발생 시각 (UTC)
     * @since 2026-05-14
     */
    public record CollectionRecordedFixturePayload(
            String collectionId,
            UUID raidId,
            String source,
            String trashType,
            Integer count,
            Integer weightG,
            OffsetDateTime collectedAt
    ) {
    }
}
