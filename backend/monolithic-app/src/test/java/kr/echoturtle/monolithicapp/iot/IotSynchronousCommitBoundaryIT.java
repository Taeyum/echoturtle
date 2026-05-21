package kr.echoturtle.monolithicapp.iot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot._support.IotMongoTimeSeriesInitializer;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.RobotCommandAckJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.RobotPositionJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.RobotStatusJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawMongoRepository;
import lombok.extern.slf4j.Slf4j;
import org.awaitility.Awaitility;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.hivemq.HiveMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IoT MQTT 동기 commit 경계 통합 테스트.
 *
 * <p>HiveMQ + PostgreSQL + MongoDB Testcontainer 를 기동하여 실제 MQTT broker 를 경유한
 * 동기 처리 경계를 검증한다.</p>
 *
 * <ul>
 *   <li>sensor publish → DB commit 동기 처리</li>
 *   <li>DISCONNECTED LWT 시나리오 → {@code status_ordered_at = received_at} 검증</li>
 *   <li>ack {@code command_id} UNIQUE dedup 검증</li>
 *   <li>pose publish → 별도 iot-worker 스레드에서 async commit 검증</li>
 * </ul>
 *
 * @since 2026-05
 */
@Slf4j
@org.junit.jupiter.api.Disabled(
        "Phase 12 Jetson MQTT 파일럿 — Dispatcher 가 도메인 핸들러를 호출하지 않으므로 sync-commit 경계 단언이 성립하지 않음. "
                + "도메인 단계 복원 시 토픽/페이로드를 eco-turtle envelope 으로 갱신한 뒤 재활성화.")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
@DisplayName("IoT MQTT 동기 commit 경계 통합 테스트")
class IotSynchronousCommitBoundaryIT {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("turtle_test")
                    .withUsername("test")
                    .withPassword("test");

    @Container
    static final MongoDBContainer mongo =
            new MongoDBContainer("mongo:7");

    @Container
    static final HiveMQContainer hivemq =
            new HiveMQContainer(DockerImageName.parse("hivemq/hivemq-ce:latest"));

    static {
        postgres.start();
        mongo.start();
        hivemq.start();
        IotMongoTimeSeriesInitializer.ensureCollection(mongo);
    }

    /** Spring 컨텍스트에 컨테이너 접속 정보를 주입한다. */
    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.data.mongodb.uri", mongo::getReplicaSetUrl);
        registry.add("spring.data.mongodb.database", () -> "test");
        registry.add("iot.mqtt.broker-uri",
                () -> "tcp://" + hivemq.getHost() + ":" + hivemq.getMqttPort());
        registry.add("iot.mqtt.username", () -> "test-user");
        registry.add("iot.mqtt.password", () -> "test-secret-not-default");
        registry.add("iot.mqtt.client-id-prefix", () -> "iot-it");
        registry.add("iot.mqtt.client-instance-id", () -> "boundary-it");
        registry.add("iot.mqtt.default-qos", () -> "1");
        registry.add("iot.mqtt.keep-alive-interval-seconds", () -> "60");
        registry.add("iot.mqtt.session-expiry-interval-seconds", () -> "86400");
        registry.add("iot.mqtt.clean-start", () -> "true");
        registry.add("iot.mqtt.automatic-reconnect", () -> "false");
        registry.add("iot.mqtt.connection-timeout-seconds", () -> "10");
    }

    @Autowired
    private TrashDetectionJpaRepository trashDetectionJpaRepository;

    @Autowired
    private RobotStatusJpaRepository robotStatusJpaRepository;

    @Autowired
    private RobotCommandAckJpaRepository robotCommandAckJpaRepository;

    @Autowired
    private RobotPositionJpaRepository robotPositionJpaRepository;

    @Autowired
    private IotEventRawMongoRepository iotEventRawMongoRepository;

    private ObjectMapper objectMapper;
    private MqttClient publisher;

    private static final String DEVICE_ID = "turtle-01";

    @BeforeEach
    void setUp() throws Exception {
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        final String brokerUri = "tcp://" + hivemq.getHost() + ":" + hivemq.getMqttPort();
        this.publisher = new MqttClient(brokerUri, "publisher-boundary-it");
        final MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(true);
        this.publisher.connect(opts);

        this.trashDetectionJpaRepository.deleteAll();
        this.robotStatusJpaRepository.deleteAll();
        this.robotCommandAckJpaRepository.deleteAll();
        this.robotPositionJpaRepository.deleteAll();
        this.iotEventRawMongoRepository.deleteAll();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (this.publisher != null && this.publisher.isConnected()) {
            this.publisher.disconnect();
        }
    }

    private byte[] toJson(final Object payload) throws Exception {
        return this.objectMapper.writeValueAsBytes(payload);
    }

    private void publish(final String topic, final byte[] payload, final int qos) throws Exception {
        final MqttMessage msg = new MqttMessage(payload);
        msg.setQos(qos);
        this.publisher.publish(topic, msg);
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        /**
         * sensor publish 후 동기 commit 경계를 검증한다.
         *
         * <p>QoS 1 이므로 broker ack 수신 후 consumer 가 commit 을 완료한 시점을 Awaitility 로 확인한다.</p>
         */
        @Test
        @DisplayName("sensor publish → trash_detection insert 가 동기 commit 된다")
        void sensorPublish_synchronousCommit() throws Exception {
            // given
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260507_0001",
                    5,
                    null,
                    new TrashDetectionPayload.PositionPayload("map", 1.0, 2.0, 0.0, "m"),
                    null,
                    "detected",
                    null,
                    OffsetDateTime.now(ZoneOffset.UTC),
                    null,
                    0.95,
                    null
            );
            final String topic = "turtle/" + DEVICE_ID + "/sensor/in";

            // when
            publish(topic, toJson(payload), 1);

            // then
            Awaitility.await()
                    .atMost(10, TimeUnit.SECONDS)
                    .pollInterval(Duration.ofMillis(200))
                    .untilAsserted(() ->
                            assertThat(trashDetectionJpaRepository.count()).isEqualTo(1L));
        }

        /**
         * DISCONNECTED LWT 수신 시 {@code status_ordered_at} 이 {@code received_at} 과 일치하는지 검증한다.
         *
         * <p>정상 IDLE status 다음 LWT DISCONNECTED 를 publish 하면
         * {@code statusOrderedAt == receivedAt} 이어야 한다.</p>
         */
        @Test
        @DisplayName("DISCONNECTED LWT publish → status_ordered_at 이 received_at 과 일치한다")
        void lwtStatus_statusOrderedAtEqualsReceivedAt() throws Exception {
            // given — IDLE 상태 먼저 저장
            final OffsetDateTime idleObservedAt = OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(10);
            final RobotStatusPayload idle = new RobotStatusPayload(
                    DEVICE_ID, "IDLE", 80, idleObservedAt);
            publish("turtle/" + DEVICE_ID + "/status/in", toJson(idle), 1);

            Awaitility.await().atMost(10, TimeUnit.SECONDS)
                    .until(() -> robotStatusJpaRepository.count() == 1L);

            // when — LWT DISCONNECTED publish
            final RobotStatusPayload lwt = new RobotStatusPayload(
                    DEVICE_ID, "DISCONNECTED", null,
                    OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(2));
            publish("turtle/" + DEVICE_ID + "/status/in", toJson(lwt), 1);

            // then — DISCONNECTED 상태에서 statusOrderedAt == receivedAt
            Awaitility.await()
                    .atMost(10, TimeUnit.SECONDS)
                    .pollInterval(Duration.ofMillis(200))
                    .untilAsserted(() -> {
                        final var statusOpt = robotStatusJpaRepository.findAll().stream()
                                .filter(e -> "DISCONNECTED".equals(e.getRobotState()))
                                .findFirst();
                        assertThat(statusOpt).isPresent();
                        final var entity = statusOpt.get();
                        // LWT: statusOrderedAt == receivedAt
                        assertThat(entity.getStatusOrderedAt())
                                .isEqualTo(entity.getReceivedAt());
                        assertThat(entity.getStatusOrderedAt())
                                .isNotEqualTo(entity.getObservedAt());
                    });
        }
    }

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        /**
         * pose publish 시 iot-worker 스레드에서 비동기 처리됨을 검증한다.
         *
         * <p>{@code @Async("iotWorkerExecutor")} 설정에 따라 worker 스레드에서 처리되며,
         * 처리 완료 후 {@code robot_position} 에 1건이 저장된다.</p>
         */
        @Test
        @DisplayName("pose publish → iot-worker 스레드에서 robot_position 저장이 완료된다")
        void posePublish_persistedOnWorkerThread() throws Exception {
            // given
            final RobotPosePayload pose = new RobotPosePayload(
                    DEVICE_ID, "map", 3.0, 4.0, 0.0, 0.5,
                    OffsetDateTime.now(ZoneOffset.UTC));
            final String topic = "turtle/" + DEVICE_ID + "/pose/in";

            // when
            publish(topic, toJson(pose), 0);

            // then — @Async 비동기 처리 후 저장 완료
            Awaitility.await()
                    .atMost(10, TimeUnit.SECONDS)
                    .pollInterval(Duration.ofMillis(200))
                    .untilAsserted(() ->
                            assertThat(robotPositionJpaRepository.count()).isEqualTo(1L));
        }
    }

    @Nested
    @DisplayName("Negative Test")
    class NegativeTest {

        /**
         * 같은 {@code command_id} 로 ack 를 2회 publish 하면 1건만 저장되는지 검증한다.
         *
         * <p>{@code ON CONFLICT (command_id) DO NOTHING} 으로 dedup 처리된다.</p>
         */
        @Test
        @DisplayName("같은 command_id 로 ack 2회 publish → 1건만 저장된다")
        void ackDedup_sameCommandId_onlyOneRow() throws Exception {
            // given
            final String commandId = UUID.randomUUID().toString();
            final CommandAckPayload ack = new CommandAckPayload(
                    commandId,
                    DEVICE_ID,
                    "ACK",
                    null,
                    OffsetDateTime.now(ZoneOffset.UTC)
            );
            final String topic = "turtle/" + DEVICE_ID + "/ack/in";

            // when — 동일 commandId 로 2회 publish
            publish(topic, toJson(ack), 1);
            Awaitility.await().atMost(5, TimeUnit.SECONDS)
                    .until(() -> robotCommandAckJpaRepository.count() == 1L);

            publish(topic, toJson(ack), 1);

            // then — dedup 으로 1건만 유지됨
            Awaitility.await()
                    .atMost(5, TimeUnit.SECONDS)
                    .pollDelay(Duration.ofSeconds(1))
                    .untilAsserted(() ->
                            assertThat(robotCommandAckJpaRepository.count()).isEqualTo(1L));
        }
    }
}
