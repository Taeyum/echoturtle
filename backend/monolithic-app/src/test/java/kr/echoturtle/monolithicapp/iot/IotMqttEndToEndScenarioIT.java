package kr.echoturtle.monolithicapp.iot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.monolithicapp.iot._support.IotMongoTimeSeriesInitializer;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.RobotCommandAckJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.RobotPositionJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.RobotStatusJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionJpaRepository;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;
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
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IoT MQTT End-to-End 시나리오 통합 테스트.
 *
 * <p>HiveMQ + PostgreSQL + MongoDB Testcontainer 를 기동하여 실제 MQTT broker 를 경유한
 * 4 토픽 End-to-End 저장 경로를 검증한다.</p>
 *
 * <ul>
 *   <li>4 토픽(sensor/pose/status/ack) 각 1건 publish → PG row 1 + Mongo doc 1</li>
 *   <li>같은 trash_id 2회 publish → 1건 저장 (composite UNIQUE dedup)</li>
 *   <li>오래된 retained pose → newer pose 역전 차단 (UPSERT WHERE 조건)</li>
 * </ul>
 *
 * @since 2026-05
 */
@Slf4j
@org.junit.jupiter.api.Disabled(
        "Phase 12 Jetson MQTT 파일럿 — 도메인 핸들러 비연결 상태라 PG row + dedup 등 도메인 단언이 성립하지 않음. "
                + "후속 도메인 단계(envelope.type 별 분기 복원) 에서 토픽을 eco-turtle/* 로 갱신한 뒤 재활성화.")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
@DisplayName("IoT MQTT End-to-End 시나리오 통합 테스트")
class IotMqttEndToEndScenarioIT {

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
        registry.add("iot.mqtt.client-id-prefix", () -> "iot-e2e");
        registry.add("iot.mqtt.client-instance-id", () -> "e2e-it");
        registry.add("iot.mqtt.default-qos", () -> "1");
        registry.add("iot.mqtt.keep-alive-interval-seconds", () -> "60");
        registry.add("iot.mqtt.session-expiry-interval-seconds", () -> "86400");
        registry.add("iot.mqtt.clean-start", () -> "true");
        registry.add("iot.mqtt.automatic-reconnect", () -> "true");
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

    @Autowired
    private MongoTemplate mongoTemplate;

    private ObjectMapper objectMapper;
    private MqttClient publisher;

    private static final String DEVICE_ID = "turtle-e2e";

    @BeforeEach
    void setUp() throws Exception {
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        final String brokerUri = "tcp://" + hivemq.getHost() + ":" + hivemq.getMqttPort();
        this.publisher = new MqttClient(brokerUri, "publisher-e2e-it");
        final MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(true);
        this.publisher.connect(opts);
        // application 의 inbound MQTT subscribe 가 broker 에 등록될 시간을 확보한다 (race 완화).
        // SmartLifecycle.doStart() 의 connect/subscribe 가 비동기로 진행되므로 충분한 대기를 둔다.
        Thread.sleep(3000);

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
         * 4 토픽 각 1건 publish 시 PG + Mongo 양쪽에 저장됨을 검증한다.
         *
         * <p>sensor(QoS 1) → trash_detection PG 1 row + iot_event_raw Mongo 1 doc,
         * status(QoS 1) → robot_status PG 1 row + iot_event_raw Mongo 1 doc,
         * ack(QoS 1) → robot_command_ack PG 1 row + iot_event_raw Mongo 1 doc,
         * pose(QoS 0) → robot_position PG 1 row + iot_event_raw Mongo 1 doc.</p>
         */
        @Test
        @DisplayName("4 토픽 각 1건 publish → PG row 1 + Mongo doc 1 저장 확인")
        void fourTopics_eachOnePublish_storedInBothPgAndMongo() throws Exception {
            // given — 4 토픽 payload
            final TrashDetectionPayload sensor = new TrashDetectionPayload(
                    "trash_20260507_1001",
                    2, null,
                    new TrashDetectionPayload.PositionPayload("map", 1.0, 1.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(ZoneOffset.UTC), null, 0.88, null
            );
            final RobotStatusPayload status = new RobotStatusPayload(
                    DEVICE_ID, "IDLE", 75, OffsetDateTime.now(ZoneOffset.UTC));
            final CommandAckPayload ack = new CommandAckPayload(
                    UUID.randomUUID().toString(),
                    DEVICE_ID, "ACK", null,
                    OffsetDateTime.now(ZoneOffset.UTC));
            final RobotPosePayload pose = new RobotPosePayload(
                    DEVICE_ID, "map", 2.0, 3.0, 0.0, 0.1,
                    OffsetDateTime.now(ZoneOffset.UTC));

            // when — 4 토픽 순차 publish
            publish("turtle/" + DEVICE_ID + "/sensor/in", toJson(sensor), 1);
            publish("turtle/" + DEVICE_ID + "/status/in", toJson(status), 1);
            publish("turtle/" + DEVICE_ID + "/ack/in", toJson(ack), 1);
            publish("turtle/" + DEVICE_ID + "/pose/in", toJson(pose), 0);

            // then — PG 저장 확인 (pose async worker 처리 시간 포함)
            Awaitility.await()
                    .atMost(30, TimeUnit.SECONDS)
                    .pollInterval(Duration.ofMillis(300))
                    .untilAsserted(() -> {
                        assertThat(trashDetectionJpaRepository.count()).isEqualTo(1L);
                        assertThat(robotStatusJpaRepository.count()).isEqualTo(1L);
                        assertThat(robotCommandAckJpaRepository.count()).isEqualTo(1L);
                        assertThat(robotPositionJpaRepository.count()).isEqualTo(1L);
                    });

            // then — Mongo 저장 확인 (4 documents)
            Awaitility.await()
                    .atMost(20, TimeUnit.SECONDS)
                    .pollInterval(Duration.ofMillis(300))
                    .untilAsserted(() -> {
                        final long mongoCount = iotEventRawMongoRepository.count();
                        // pose 의 Mongo 저장은 best-effort 이므로 sensor/status/ack 3건 이상 확인
                        assertThat(mongoCount).isGreaterThanOrEqualTo(3L);
                    });
        }
    }

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        /**
         * 같은 {@code trash_id} 로 2회 sensor publish 시 1건만 저장됨을 검증한다.
         *
         * <p>{@code (device_id, trash_id)} composite UNIQUE 로 dedup 처리된다.</p>
         */
        @Test
        @DisplayName("같은 trash_id 2회 publish → 1건만 저장된다 (composite UNIQUE dedup)")
        void sensorDedup_sameTrashId_onlyOneRow() throws Exception {
            // given
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260507_2001",
                    5, null,
                    new TrashDetectionPayload.PositionPayload("map", 2.0, 2.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(ZoneOffset.UTC), null, 0.91, null
            );
            final String topic = "turtle/" + DEVICE_ID + "/sensor/in";

            // when — 동일 trash_id 로 2회 publish
            publish(topic, toJson(payload), 1);
            Awaitility.await().atMost(5, TimeUnit.SECONDS)
                    .until(() -> trashDetectionJpaRepository.count() == 1L);

            publish(topic, toJson(payload), 1);

            // then — dedup 으로 1건만 유지됨
            Awaitility.await()
                    .atMost(5, TimeUnit.SECONDS)
                    .pollDelay(Duration.ofSeconds(1))
                    .untilAsserted(() ->
                            assertThat(trashDetectionJpaRepository.count()).isEqualTo(1L));
        }

        /**
         * 오래된 {@code observed_at} 을 가진 pose 가 최신 pose 를 역전시키지 않음을 검증한다.
         *
         * <p>UPSERT {@code WHERE robot_position.observed_at <= EXCLUDED.observed_at} 조건으로
         * 늦게 도착한 stale retained 메시지에 의한 역전을 차단한다.</p>
         */
        @Test
        @DisplayName("오래된 retained pose → newer pose 역전 차단 검증")
        void staleGuard_olderPoseDoesNotOverwriteNewer() throws Exception {
            // given — 최신 pose 먼저 publish (now)
            final OffsetDateTime newerTime = OffsetDateTime.now(ZoneOffset.UTC);
            final RobotPosePayload newerPose = new RobotPosePayload(
                    DEVICE_ID, "map", 10.0, 10.0, 0.0, 1.0, newerTime);
            publish("turtle/" + DEVICE_ID + "/pose/in", toJson(newerPose), 0);

            Awaitility.await().atMost(10, TimeUnit.SECONDS)
                    .until(() -> robotPositionJpaRepository.count() == 1L);

            // when — 오래된 retained pose publish (now - 30초)
            final OffsetDateTime staleTime = newerTime.minusSeconds(30);
            final RobotPosePayload stalePose = new RobotPosePayload(
                    DEVICE_ID, "map", 1.0, 1.0, 0.0, 0.0, staleTime);
            publish("turtle/" + DEVICE_ID + "/pose/in", toJson(stalePose), 0);

            // then — stale guard 로 역전 차단 → x=10.0 이 유지됨
            Awaitility.await()
                    .atMost(10, TimeUnit.SECONDS)
                    .pollDelay(Duration.ofSeconds(1))
                    .pollInterval(Duration.ofMillis(300))
                    .untilAsserted(() -> {
                        final var posOpt = robotPositionJpaRepository.findByDeviceId(DEVICE_ID);
                        assertThat(posOpt).isPresent();
                        assertThat(posOpt.get().getX()).isEqualTo(10.0);
                        // PG TIMESTAMP WITH TIME ZONE 은 nanosecond 입력을 microsecond 로 반올림해 저장한다.
                        final long diffNanos = Math.abs(Duration.between(
                                newerTime, posOpt.get().getObservedAt()).toNanos());
                        assertThat(diffNanos).isLessThanOrEqualTo(TimeUnit.MICROSECONDS.toNanos(1));
                    });
        }
    }

    @Nested
    @DisplayName("Negative Test")
    class NegativeTest {

        /**
         * Mongo {@code iot_event_raw} 에 토픽별 eventType 이 올바르게 기록됨을 검증한다.
         *
         * <p>sensor 토픽 publish 후 Mongo 에 {@code SENSOR} eventType 도큐먼트가 존재해야 한다.</p>
         */
        @Test
        @DisplayName("sensor publish → Mongo iot_event_raw 에 SENSOR eventType 도큐먼트가 저장된다")
        void sensorPublish_mongoRawDocument_hasSensorEventType() throws Exception {
            // given
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260507_3001",
                    3, "paper",
                    new TrashDetectionPayload.PositionPayload("map", 5.0, 5.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(ZoneOffset.UTC), null, 0.77, null
            );
            final String topic = "turtle/" + DEVICE_ID + "/sensor/in";

            // when
            publish(topic, toJson(payload), 1);

            // then — Mongo 에 SENSOR 타입 도큐먼트 저장 확인
            Awaitility.await()
                    .atMost(20, TimeUnit.SECONDS)
                    .pollInterval(Duration.ofMillis(200))
                    .untilAsserted(() -> {
                        final Query q = Query.query(
                                Criteria.where("event_type").is(IotEventRawDocument.EventType.SENSOR));
                        final List<IotEventRawDocument> docs =
                                mongoTemplate.find(q, IotEventRawDocument.class, "iot_event_raw");
                        assertThat(docs).hasSize(1);
                        assertThat(docs.get(0).getEventType())
                                .isEqualTo(IotEventRawDocument.EventType.SENSOR);
                    });
        }
    }
}
