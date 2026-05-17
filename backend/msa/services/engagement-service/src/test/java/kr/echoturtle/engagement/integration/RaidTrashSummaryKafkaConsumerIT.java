package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.domain.RaidTrashSummary;
import kr.echoturtle.engagement.domain.RaidTrashSummaryId;
import kr.echoturtle.engagement.domain.TrashType;
import kr.echoturtle.engagement.infrastructure.persistence.RaidTrashSummaryRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * RaidTrashSummary Kafka consumer 런타임 통합 테스트.
 *
 * <p>실제 Kafka broker (Testcontainers) 로 발행한 메시지가 {@code @KafkaListener} wiring 을 거쳐
 * header binding, ce_source/ce_type 검증, offset commit, DB UPSERT 까지 완주하는지 검증한다.
 * Awaitility 로 비동기 listener 처리 완료를 최대 20초간 polling 으로 대기한다.</p>
 *
 * <p>본 클래스는 wiring 검증 1차 책임이며, skip 분기·UPSERT 누적 로직은
 * {@link RaidTrashSummaryFlowTest} 가 직접 호출로 커버한다.</p>
 *
 * @since 2026-05-13
 */
@Tag("integration")
@DisplayName("RaidTrashSummary Kafka consumer 런타임 통합 테스트")
class RaidTrashSummaryKafkaConsumerIT extends EngagementIntegrationTestBase {

    private static final String VALID_SOURCE = "/turtle/robot-collection-service";
    private static final String VALID_TYPE = "turtle.collection.recorded.v1";

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private RaidTrashSummaryRepository repository;

    @BeforeEach
    void cleanupSummary() {
        this.repository.deleteAll();
    }

    @Test
    @DisplayName("KafkaTemplate 으로 발행한 정상 이벤트가 listener wiring 을 거쳐 DB 에 반영된다")
    void publishedEvent_consumedAndPersisted() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final ProducerRecord<String, String> record = buildRecord(VALID_SOURCE, VALID_TYPE,
                buildEnvelope(raidId, "PLASTIC", 3));

        this.kafkaTemplate.send(record).get();

        await().atMost(Duration.ofSeconds(20))
                .pollInterval(Duration.ofMillis(500))
                .untilAsserted(() -> {
                    final Optional<RaidTrashSummary> row = this.repository.findById(
                            new RaidTrashSummaryId(raidId, TrashType.PLASTIC));
                    assertThat(row).isPresent();
                    assertThat(row.get().getCount()).isEqualTo(3);
                });
    }

    @Test
    @DisplayName("ce_source 가 다른 이벤트는 listener 가 skip 하여 DB 행이 생성되지 않는다")
    void wrongCeSource_skippedAtListener() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final ProducerRecord<String, String> record = buildRecord(
                "/turtle/unknown-service", VALID_TYPE, buildEnvelope(raidId, "METAL", 1));

        this.kafkaTemplate.send(record).get();

        // 5 초 polling 후에도 행이 없어야 한다 (listener 가 ack + skip)
        await().pollDelay(Duration.ofSeconds(3))
                .atMost(Duration.ofSeconds(8))
                .untilAsserted(() -> assertThat(this.repository.count()).isZero());
    }

    @Test
    @DisplayName("ce_type 이 다른 이벤트는 listener 가 skip 하여 DB 행이 생성되지 않는다")
    void wrongCeType_skippedAtListener() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final ProducerRecord<String, String> record = buildRecord(
                VALID_SOURCE, "turtle.other.event.v1", buildEnvelope(raidId, "GLASS", 1));

        this.kafkaTemplate.send(record).get();

        await().pollDelay(Duration.ofSeconds(3))
                .atMost(Duration.ofSeconds(8))
                .untilAsserted(() -> assertThat(this.repository.count()).isZero());
    }

    @Test
    @DisplayName("ce_source 헤더 누락 이벤트는 binding exception 없이 listener 가 skip 한다")
    void missingCeSourceHeader_skippedWithoutBindingException() throws Exception {
        final UUID raidId = UUID.randomUUID();
        // ce_source 헤더를 부착하지 않은 ProducerRecord
        final ProducerRecord<String, String> record = new ProducerRecord<>(
                TurtleTopics.COLLECTION_RECORDED_V1, raidId.toString(),
                buildEnvelope(raidId, "PAPER", 1));
        record.headers().add("ce_type", VALID_TYPE.getBytes(StandardCharsets.UTF_8));

        this.kafkaTemplate.send(record).get();

        await().pollDelay(Duration.ofSeconds(3))
                .atMost(Duration.ofSeconds(8))
                .untilAsserted(() -> assertThat(this.repository.count()).isZero());
    }

    private ProducerRecord<String, String> buildRecord(
            final String ceSource, final String ceType, final String envelope) {
        final ProducerRecord<String, String> record = new ProducerRecord<>(
                TurtleTopics.COLLECTION_RECORDED_V1, UUID.randomUUID().toString(), envelope);
        record.headers().add("ce_source", ceSource.getBytes(StandardCharsets.UTF_8));
        record.headers().add("ce_type", ceType.getBytes(StandardCharsets.UTF_8));
        return record;
    }

    private String buildEnvelope(final UUID raidId, final String trashType, final int count) {
        return """
                {
                  "id": "%s",
                  "source": "%s",
                  "specversion": "1.0",
                  "type": "%s",
                  "data": {
                    "raidId": "%s",
                    "trashType": "%s",
                    "count": %d
                  }
                }
                """.formatted(UUID.randomUUID(), VALID_SOURCE, VALID_TYPE, raidId, trashType, count);
    }
}
