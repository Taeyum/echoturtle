package kr.echoturtle.engagement.integration;

import kr.echoturtle.engagement.application.RaidTrashSummaryQueryService;
import kr.echoturtle.engagement.domain.RaidTrashSummary;
import kr.echoturtle.engagement.domain.RaidTrashSummaryId;
import kr.echoturtle.engagement.domain.TrashType;
import kr.echoturtle.engagement.infrastructure.kafka.RobotCollectionDetectedConsumer;
import kr.echoturtle.engagement.infrastructure.persistence.RaidTrashSummaryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RaidTrashSummary 수거 집계 처리 로직 통합 테스트.
 *
 * <p>{@link RobotCollectionDetectedConsumer#process(String, String, String)} 를 직접 호출하여
 * skip 분기와 UPSERT 누적 로직을 검증한다. Kafka listener 어노테이션, header binding, offset commit
 * 등 wiring 측면은 별도 {@link RaidTrashSummaryKafkaConsumerIT} 가 KafkaTemplate 으로 검증한다.</p>
 *
 * <p>Happy 5 / Edge 3 / Negative 5 = 13 케이스 구성.</p>
 *
 * @since 2026-05-13
 */
@Tag("integration")
@DisplayName("RaidTrashSummary 처리 로직 통합 테스트")
class RaidTrashSummaryFlowTest extends EngagementIntegrationTestBase {

    private static final String VALID_SOURCE = "/turtle/robot-collection-service";
    private static final String VALID_TYPE = "turtle.collection.recorded.v1";

    @Autowired
    private RaidTrashSummaryRepository repository;

    @Autowired
    private RaidTrashSummaryQueryService queryService;

    @Autowired
    private RobotCollectionDetectedConsumer consumer;


    @BeforeEach
    void cleanupSummary() {
        this.repository.deleteAll();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("동일 (raidId, trashType) 이벤트 3건 발행 후 count = 3")
        void sameRaidAndType_3events_count3() {
            final UUID raidId = UUID.randomUUID();
            final String payload = buildPayload(raidId, "PLASTIC");

            consumer.process(payload, VALID_SOURCE, VALID_TYPE);
            consumer.process(payload, VALID_SOURCE, VALID_TYPE);
            consumer.process(payload, VALID_SOURCE, VALID_TYPE);

            final Optional<RaidTrashSummary> row = repository.findById(
                    new RaidTrashSummaryId(raidId, TrashType.PLASTIC));
            assertThat(row).isPresent();
            assertThat(row.get().getCount()).isEqualTo(3);
        }

        @Test
        @DisplayName("동일 raidId + 다른 trashType 3종 이벤트 각 1건 → 3 row")
        void sameRaid_3differentTypes_3rows() {
            final UUID raidId = UUID.randomUUID();

            consumer.process(buildPayload(raidId, "PLASTIC"), VALID_SOURCE, VALID_TYPE);
            consumer.process(buildPayload(raidId, "METAL"), VALID_SOURCE, VALID_TYPE);
            consumer.process(buildPayload(raidId, "GLASS"), VALID_SOURCE, VALID_TYPE);

            final List<RaidTrashSummary> rows = repository.findByRaidIdOrderByTrashTypeAsc(raidId);
            assertThat(rows).hasSize(3);
            assertThat(rows.stream().map(row -> row.getTrashType().name()).toList())
                    .containsExactly("GLASS", "METAL", "PLASTIC");
        }

        @Test
        @DisplayName("GET 서비스 응답의 raidId 와 items 가 DB 집계와 일치한다")
        void getApi_responseMapsCorrectly() {
            final UUID raidId = UUID.randomUUID();
            consumer.process(buildPayload(raidId, "PAPER"), VALID_SOURCE, VALID_TYPE);
            consumer.process(buildPayload(raidId, "PAPER"), VALID_SOURCE, VALID_TYPE);

            final List<RaidTrashSummary> summaries = queryService.findByRaidId(raidId);

            assertThat(summaries).hasSize(1);
            assertThat(summaries.get(0).getRaidId()).isEqualTo(raidId);
            assertThat(summaries.get(0).getTrashType()).isEqualTo(TrashType.PAPER);
            assertThat(summaries.get(0).getCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("count가 1보다 큰 이벤트를 소비하면 count에 수거 개수만큼 반영한다")
        void eventCountGreaterThanOne_countUsesPayloadCount() {
            final UUID raidId = UUID.randomUUID();

            consumer.process(buildPayload(raidId, "PLASTIC", 5), VALID_SOURCE, VALID_TYPE);
            consumer.process(buildPayload(raidId, "PLASTIC", 2), VALID_SOURCE, VALID_TYPE);

            final Optional<RaidTrashSummary> row = repository.findById(
                    new RaidTrashSummaryId(raidId, TrashType.PLASTIC));
            assertThat(row).isPresent();
            assertThat(row.get().getCount()).isEqualTo(7);
        }

        @Test
        @DisplayName("이벤트 소비 후 updatedAt 이 null 이 아닌 값으로 설정된다")
        void updatedAt_isNotNull_afterUpsert() {
            final UUID raidId = UUID.randomUUID();
            consumer.process(buildPayload(raidId, "ORGANIC"), VALID_SOURCE, VALID_TYPE);

            final Optional<RaidTrashSummary> row = repository.findById(
                    new RaidTrashSummaryId(raidId, TrashType.ORGANIC));
            assertThat(row).isPresent();
            assertThat(row.get().getUpdatedAt()).isNotNull();
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("동일 (raidId, trashType) 5회 UPSERT → count = 5 누적 집계 확인")
        void upsert_5times_count5() {
            final UUID raidId = UUID.randomUUID();
            final String payload = buildPayload(raidId, "OTHER");

            for (int i = 0; i < 5; i++) {
                consumer.process(payload, VALID_SOURCE, VALID_TYPE);
            }

            final Optional<RaidTrashSummary> row = repository.findById(
                    new RaidTrashSummaryId(raidId, TrashType.OTHER));
            assertThat(row).isPresent();
            assertThat(row.get().getCount()).isEqualTo(5);
        }

        @Test
        @DisplayName("집계 행이 없는 raidId GET 요청 → 빈 목록 반환")
        void getRaid_noRows_emptyItems() {
            final UUID unknownRaidId = UUID.randomUUID();

            final List<RaidTrashSummary> summaries = queryService.findByRaidId(unknownRaidId);

            assertThat(summaries).isEmpty();
        }

        @Test
        @DisplayName("raidId = null 이벤트 수신 시 집계를 갱신하지 않는다")
        void nullRaidId_skipsUpsert() {
            final String payload = buildPayloadNullRaid("METAL");
            final long before = repository.count();

            consumer.process(payload, VALID_SOURCE, VALID_TYPE);

            assertThat(repository.count()).isEqualTo(before);
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("ce_source 가 null 이면 집계를 갱신하지 않는다")
        void nullCeSource_skipsUpsert() {
            final UUID raidId = UUID.randomUUID();
            final long before = repository.count();

            consumer.process(buildPayload(raidId, "PLASTIC"), null, VALID_TYPE);

            assertThat(repository.count()).isEqualTo(before);
        }

        @Test
        @DisplayName("잘못된 ce_source 수신 시 집계를 갱신하지 않는다")
        void wrongCeSource_skipsUpsert() {
            final UUID raidId = UUID.randomUUID();
            final long before = repository.count();

            consumer.process(
                    buildPayload(raidId, "PLASTIC"),
                    "/turtle/unknown-service",
                    VALID_TYPE);

            assertThat(repository.count()).isEqualTo(before);
        }

        @Test
        @DisplayName("ce_type 이 null 이거나 mismatch 면 집계를 갱신하지 않는다")
        void wrongCeType_skipsUpsert() {
            final UUID raidId = UUID.randomUUID();
            final long before = repository.count();

            consumer.process(buildPayload(raidId, "PLASTIC"), VALID_SOURCE, null);
            consumer.process(buildPayload(raidId, "PLASTIC"), VALID_SOURCE, "turtle.other.event.v1");

            assertThat(repository.count()).isEqualTo(before);
        }

        @Test
        @DisplayName("알 수 없는 trashType 수신 시 집계를 갱신하지 않는다")
        void unknownTrashType_skipsUpsert() {
            final UUID raidId = UUID.randomUUID();
            final long before = repository.count();

            consumer.process(buildPayload(raidId, "UNKNOWN_TYPE"), VALID_SOURCE, VALID_TYPE);

            assertThat(repository.count()).isEqualTo(before);
        }

        @Test
        @DisplayName("잘못된 UUID 형식의 raidId 수신 시 집계를 갱신하지 않는다")
        void malformedRaidId_skipsUpsert() {
            final String payload = buildPayloadRaw("not-a-uuid", "PLASTIC");
            final long before = repository.count();

            consumer.process(payload, VALID_SOURCE, VALID_TYPE);

            assertThat(repository.count()).isEqualTo(before);
        }

        @Test
        @DisplayName("count가 0 이하이면 집계를 갱신하지 않는다")
        void nonPositiveCount_skipsUpsert() {
            final UUID raidId = UUID.randomUUID();
            final long before = repository.count();

            consumer.process(buildPayload(raidId, "PLASTIC", 0), VALID_SOURCE, VALID_TYPE);

            assertThat(repository.count()).isEqualTo(before);
        }
    }

    // ─── Helper ────────────────────────────────────────────────────────────────

    private String buildPayload(final UUID raidId, final String trashType) {
        return buildPayload(raidId, trashType, 1);
    }

    private String buildPayload(final UUID raidId, final String trashType, final int count) {
        return """
                {
                  "id": "%s",
                  "source": "/turtle/robot-collection-service",
                  "type": "turtle.collection.recorded.v1",
                  "data": {
                    "raidId": "%s",
                    "trashType": "%s",
                    "count": %d
                  }
                }
                """.formatted(UUID.randomUUID(), raidId, trashType, count);
    }

    private String buildPayloadNullRaid(final String trashType) {
        return """
                {
                  "id": "%s",
                  "source": "/turtle/robot-collection-service",
                  "type": "turtle.collection.recorded.v1",
                  "data": {
                    "raidId": null,
                    "trashType": "%s",
                    "count": 1
                  }
                }
                """.formatted(UUID.randomUUID(), trashType);
    }

    private String buildPayloadRaw(final String rawRaidId, final String trashType) {
        return """
                {
                  "id": "%s",
                  "source": "/turtle/robot-collection-service",
                  "type": "turtle.collection.recorded.v1",
                  "data": {
                    "raidId": "%s",
                    "trashType": "%s",
                    "count": 1
                  }
                }
                """.formatted(UUID.randomUUID(), rawRaidId, trashType);
    }
}
