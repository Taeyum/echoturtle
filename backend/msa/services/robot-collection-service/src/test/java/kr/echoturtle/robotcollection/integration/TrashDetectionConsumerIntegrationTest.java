package kr.echoturtle.robotcollection.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.robotcollection.application.event.TrashDetectionDetectedEvent;
import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.DetectionStatus;
import kr.echoturtle.robotcollection.infrastructure.robotdevice.RobotDeviceCurrentRaidClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.stereotype.Component;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.concurrent.atomic.AtomicInteger;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * {@link kr.echoturtle.robotcollection.infrastructure.kafka.TrashDetectionConsumer} Testcontainers 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL + EmbeddedKafka + MockBean(RobotDeviceCurrentRaidClient) 조합으로
 * 실제 Kafka event → consumer → PG insert 흐름을 end-to-end 검증한다.</p>
 *
 * <p><b>robot-device-service</b>: 외부 서비스 호출은 {@code @MockBean} 으로 대체하여
 * 인프라 의존성 없이 실행 가능하다.</p>
 *
 * <p>LOST status 통합 케이스에서는 PG row 는 존재하나 recorded 이벤트는 발행되지 않아야 한다.
 * recorded topic 수신은 {@code TrashDetectionRecordedPublisher} 가 skip 하므로
 * PG row 존재 + recorded topic 0 메시지를 검증한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("integration")
@Tag("integration")
@DirtiesContext
@EmbeddedKafka(
        partitions = 1,
        topics = {
                TurtleTopics.TRASH_DETECTED_V1,
                TurtleTopics.TRASH_DETECTION_RECORDED_V1
        },
        brokerProperties = {
                "listeners=PLAINTEXT://localhost:${spring.embedded.kafka.brokers}",
                "auto.create.topics.enable=true"
        }
)
@DisplayName("TrashDetectionConsumer 통합 테스트")
@Import(TrashDetectionConsumerIntegrationTest.RecordedTopicListenerConfig.class)
class TrashDetectionConsumerIntegrationTest {

    private static final UUID RAID_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 5, 17, 12, 0, 0, 0, ZoneOffset.UTC);

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("turtle_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .withInitScript("db/init/00_postgis_extension.sql")
            .withReuse(true);

    @DynamicPropertySource
    static void overrideDataSource(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                pg.getJdbcUrl() + "?currentSchema=robot_collection&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", pg::getUsername);
        registry.add("spring.datasource.password", pg::getPassword);
    }

    @Autowired
    private TrashDetectionRepository trashDetectionRepository;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RobotDeviceCurrentRaidClient robotDeviceCurrentRaidClient;

    @Autowired
    private RecordedTopicListener recordedTopicListener;

    @BeforeEach
    void resetRecordedListener() {
        this.recordedTopicListener.reset();
    }

    // ─── Happy (40%) ──────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 감지 이벤트 → PG insert 검증")
    class HappyCase {

        @Test
        @DisplayName("DETECTED 이벤트 발행 → consumer → PG row 생성 검증")
        void DETECTED_이벤트_PG_insert() throws Exception {
            // given
            final String trashId = "integration-trash-" + UUID.randomUUID();
            final String deviceId = "device-A";
            when(robotDeviceCurrentRaidClient.findCurrentRaidId(anyString()))
                    .thenReturn(Optional.of(RAID_ID));

            // when
            publish(trashId, deviceId, "DETECTED");

            // then
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                final boolean exists = trashDetectionRepository
                        .findByDeviceIdAndTrashId(deviceId, trashId)
                        .isPresent();
                assertThat(exists).isTrue();
            });
        }

        @Test
        @DisplayName("TRACKED 이벤트 발행 → consumer → PG row detection_status=TRACKED 검증")
        void TRACKED_이벤트_PG_insert_status() throws Exception {
            // given
            final String trashId = "integration-trash-tracked-" + UUID.randomUUID();
            final String deviceId = "device-B";
            when(robotDeviceCurrentRaidClient.findCurrentRaidId(anyString()))
                    .thenReturn(Optional.of(RAID_ID));

            // when
            publish(trashId, deviceId, "TRACKED");

            // then
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                final var found = trashDetectionRepository
                        .findByDeviceIdAndTrashId(deviceId, trashId);
                assertThat(found).isPresent();
                assertThat(found.get().getDetectionStatus()).isEqualTo(DetectionStatus.TRACKED);
            });
        }
    }

    // ─── Edge (30%) ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: LOST status — PG row 존재 + recorded 미발행")
    class EdgeCase {

        @Test
        @DisplayName("LOST 이벤트 → PG row detection_status=LOST 저장 + raidId non-null 이지만 publisher skip")
        void LOST_이벤트_PG_row_존재_published_skip() throws Exception {
            // given — raidId 보강은 성공하지만 LOST 이므로 publisher skip
            final String trashId = "integration-trash-lost-" + UUID.randomUUID();
            final String deviceId = "device-C";
            when(robotDeviceCurrentRaidClient.findCurrentRaidId(anyString()))
                    .thenReturn(Optional.of(RAID_ID));

            // when
            publish(trashId, deviceId, "LOST");

            // then — PG row 는 존재 (LOST 도 저장 대상)
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                final var found = trashDetectionRepository
                        .findByDeviceIdAndTrashId(deviceId, trashId);
                assertThat(found).isPresent();
                assertThat(found.get().getDetectionStatus()).isEqualTo(DetectionStatus.LOST);
                // raidId 는 non-null (robot-device 조회 성공)
                assertThat(found.get().getRaidId()).isEqualTo(RAID_ID);
            });

            // then — recorded topic 0 메시지 검증 (live/replay 정합 — publisher skip)
            // 3초 동안 recorded 메시지가 0건 유지되어야 한다
            await().during(3, TimeUnit.SECONDS).atMost(4, TimeUnit.SECONDS).until(
                    () -> recordedTopicListener.getCount() == 0);
        }

        @Test
        @DisplayName("raidId 보강 실패(fail-closed) → PG row 존재하되 raidId=null")
        void raidId_fail_closed_PG_row_raidId_null() throws Exception {
            // given
            final String trashId = "integration-trash-failclosed-" + UUID.randomUUID();
            final String deviceId = "device-D";
            when(robotDeviceCurrentRaidClient.findCurrentRaidId(anyString()))
                    .thenReturn(Optional.empty());

            // when
            publish(trashId, deviceId, "DETECTED");

            // then — PG row 존재, raidId=null
            await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                final var found = trashDetectionRepository
                        .findByDeviceIdAndTrashId(deviceId, trashId);
                assertThat(found).isPresent();
                assertThat(found.get().getRaidId()).isNull();
            });
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 중복 이벤트 멱등 처리")
    class NegativeCase {

        @Test
        @DisplayName("동일 (device_id, trash_id) 를 2 번 발행해도 PG row 는 1 건만 존재")
        void 중복_이벤트_멱등_처리() throws Exception {
            // given
            final String trashId = "integration-trash-dedup-" + UUID.randomUUID();
            final String deviceId = "device-E";
            when(robotDeviceCurrentRaidClient.findCurrentRaidId(anyString()))
                    .thenReturn(Optional.of(RAID_ID));

            // when — 첫 번째 이벤트 발행 후 PG row 생성 확인 후 두 번째 발행 (dedup 목적)
            publish(trashId, deviceId, "DETECTED");
            await().atMost(8, TimeUnit.SECONDS).until(() ->
                    trashDetectionRepository.findByDeviceIdAndTrashId(deviceId, trashId).isPresent());
            publish(trashId, deviceId, "DETECTED");

            // then — 1 건만 존재
            await().atMost(15, TimeUnit.SECONDS).untilAsserted(() -> {
                final long count = trashDetectionRepository.findAll().stream()
                        .filter(e -> e.getDeviceId().equals(deviceId) && e.getTrashId().equals(trashId))
                        .count();
                assertThat(count).isEqualTo(1);
            });
        }
    }

    private void publish(final String trashId, final String deviceId, final String status) throws Exception {
        final TrashDetectionDetectedEvent event = new TrashDetectionDetectedEvent(
                trashId,
                deviceId,
                1,
                "PLASTIC",
                status,
                NOW,
                null,
                new TrashDetectionDetectedEvent.Position(1.0, 2.0, 0.0),
                null,
                new TrashDetectionDetectedEvent.Size(0.3, 0.3, 0.1),
                0.95,
                null
        );
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                UUID.randomUUID().toString(),
                "/turtle/mqtt-bridge-service",
                TurtleEventTypes.TRASH_DETECTED_V1,
                NOW,
                event
        );
        final String json = this.objectMapper.writeValueAsString(envelope);

        // CloudEvents 헤더를 포함하여 발행 (consumer 의 ce_source 검증 통과를 위해 필수)
        final org.apache.kafka.clients.producer.ProducerRecord<String, String> record =
                new org.apache.kafka.clients.producer.ProducerRecord<>(
                        TurtleTopics.TRASH_DETECTED_V1, null, trashId, json);
        record.headers().add(new org.apache.kafka.common.header.internals.RecordHeader(
                "ce_source", "/turtle/mqtt-bridge-service".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        record.headers().add(new org.apache.kafka.common.header.internals.RecordHeader(
                "ce_type", TurtleEventTypes.TRASH_DETECTED_V1.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        this.kafkaTemplate.send(record).get(5, TimeUnit.SECONDS);
    }

    /**
     * recorded topic 의 수신 메시지 수를 세는 테스트 전용 listener.
     *
     * <p>LOST skip / fail-closed raidId skip 등 publisher 측 skip 정책이 정상 동작하면
     * 본 listener 의 카운트는 0 으로 유지된다.</p>
     */
    @Component
    static class RecordedTopicListener {

        private final AtomicInteger count = new AtomicInteger(0);

        @KafkaListener(
                topics = TurtleTopics.TRASH_DETECTION_RECORDED_V1,
                groupId = "test-recorded-topic-listener",
                autoStartup = "true"
        )
        public void onRecorded(final String payload) {
            this.count.incrementAndGet();
        }

        int getCount() {
            return this.count.get();
        }

        void reset() {
            this.count.set(0);
        }
    }

    @TestConfiguration
    static class RecordedTopicListenerConfig {

        @org.springframework.context.annotation.Bean
        RecordedTopicListener recordedTopicListener() {
            return new RecordedTopicListener();
        }
    }
}
