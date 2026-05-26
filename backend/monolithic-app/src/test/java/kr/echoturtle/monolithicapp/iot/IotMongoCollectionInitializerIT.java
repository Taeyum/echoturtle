package kr.echoturtle.monolithicapp.iot;

import com.mongodb.client.MongoDatabase;
import kr.echoturtle.monolithicapp.iot._support.IotMongoTimeSeriesInitializer;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotMongoCollectionInitializer;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.hivemq.HiveMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * IoT MongoDB Collection Initializer 통합 테스트.
 *
 * <p>MongoDB Testcontainer 를 기동하여 {@code iot_event_raw} Time Series collection 의
 * 정상 startup 통과 및 TTL 누락 시 fail-fast 를 검증한다.</p>
 *
 * <ul>
 *   <li>정상 startup → collection 존재 + TTL + timeField 검증 통과</li>
 *   <li>TTL 누락 시뮬레이션 → fail-fast ({@link IllegalStateException})</li>
 * </ul>
 *
 * @since 2026-05
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
@DisplayName("IoT MongoDB Collection Initializer 통합 테스트")
class IotMongoCollectionInitializerIT {

    private static final Logger log = LoggerFactory.getLogger(IotMongoCollectionInitializerIT.class);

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
        registry.add("iot.mqtt.client-id-prefix", () -> "iot-mongo");
        registry.add("iot.mqtt.client-instance-id", () -> "mongo-it");
        registry.add("iot.mqtt.default-qos", () -> "1");
        registry.add("iot.mqtt.keep-alive-interval-seconds", () -> "60");
        registry.add("iot.mqtt.session-expiry-interval-seconds", () -> "86400");
        registry.add("iot.mqtt.clean-start", () -> "true");
        registry.add("iot.mqtt.automatic-reconnect", () -> "false");
        registry.add("iot.mqtt.connection-timeout-seconds", () -> "10");
    }

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private IotMongoCollectionInitializer collectionInitializer;

    private static final String COLLECTION = "iot_event_raw";
    private static final long VALID_TTL_SEC = 14L * 24 * 3600;

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        /**
         * 정상 startup 시 {@code iot_event_raw} collection 이 존재하고 TTL/timeField 검증을 통과함을 검증한다.
         *
         * <p>Spring Boot 기동 시 {@code MongoConfig} 또는 초기화 Bean 이 Time Series collection 을
         * 생성했다고 가정한다. {@code verify()} 호출이 예외 없이 완료되어야 한다.</p>
         */
        @Test
        @DisplayName("정상 startup → collection 존재 + TTL + timeField 검증 통과")
        void verify_normalStartup_passes() {
            // given — iot_event_raw Time Series collection 이 존재하지 않으면 직접 생성
            final MongoDatabase db = mongoTemplate.getDb();
            final Document filter = new Document("name", COLLECTION);
            final Document listResult = db.runCommand(
                    new Document("listCollections", 1).append("filter", filter));
            final Document cursor = (Document) listResult.get("cursor");
            @SuppressWarnings("unchecked")
            final List<Document> firstBatch = (List<Document>) cursor.get("firstBatch");

            if (firstBatch.isEmpty()) {
                // Time Series collection 생성
                final Document timeseries = new Document("timeField", "observed_at")
                        .append("granularity", "seconds");
                db.runCommand(
                        new Document("create", COLLECTION)
                                .append("timeseries", timeseries)
                                .append("expireAfterSeconds", VALID_TTL_SEC)
                );
                log.info("테스트용 iot_event_raw Time Series collection 생성 완료");
            }

            // when / then — ensureCollection() 이 예외 없이 완료되어야 함
            collectionInitializer.ensureCollection();

            // then — collection 이 실제로 존재함 확인
            final boolean exists = mongoTemplate.collectionExists(COLLECTION);
            assertThat(exists).isTrue();
        }

        /**
         * collection 이 부재 상태일 때 {@link IotMongoCollectionInitializer#ensureCollection()}
         * 가 Time Series 옵션으로 자동 생성하고 검증을 통과하는지 검증한다.
         *
         * <p>2026-05 운영 트랩 회피 — 모놀리식 prod 첫 부팅 시 collection 미존재로
         * 부팅 차단되던 시나리오를 idempotent 한 ensure 로 해결한다.</p>
         */
        @Test
        @DisplayName("collection 미존재 → ensureCollection() 이 Time Series 옵션으로 자동 생성")
        void ensureCollection_missing_autoCreatesTimeSeries() {
            // given — collection drop 으로 미존재 상태 시뮬레이션
            final MongoDatabase db = mongoTemplate.getDb();
            try {
                db.getCollection(COLLECTION).drop();
            } catch (Exception e) {
                log.debug("collection drop 실패 (없으면 무시): {}", e.getMessage());
            }
            assertThat(mongoTemplate.collectionExists(COLLECTION)).isFalse();

            // when — ensureCollection 호출
            collectionInitializer.ensureCollection();

            // then — Time Series collection 이 자동 생성됨
            assertThat(mongoTemplate.collectionExists(COLLECTION)).isTrue();

            final Document filter = new Document("name", COLLECTION);
            final Document listResult = db.runCommand(
                    new Document("listCollections", 1).append("filter", filter));
            final Document cursor = (Document) listResult.get("cursor");
            @SuppressWarnings("unchecked")
            final List<Document> batch = (List<Document>) cursor.get("firstBatch");
            assertThat(batch).hasSize(1);

            final Document options = (Document) batch.get(0).get("options");
            final Document ts = (Document) options.get("timeseries");
            assertThat(ts).isNotNull();
            assertThat(ts.getString("timeField")).isEqualTo("observed_at");
            assertThat(options.getLong("expireAfterSeconds")).isEqualTo(VALID_TTL_SEC);
        }
    }

    @Nested
    @DisplayName("Negative Test — fail-fast 케이스")
    class NegativeTest {

        /**
         * TTL 이 누락된 일반 collection 이 존재할 때 {@link IotMongoCollectionInitializer} 가
         * {@link IllegalStateException} 을 던지며 fail-fast 하는지 검증한다.
         *
         * <p>기존 collection 을 drop 하고 TTL 없는 일반 collection 을 수동 생성하여 시뮬레이션한다.</p>
         */
        @Test
        @DisplayName("TTL 누락 일반 collection → verify() 가 IllegalStateException 을 던진다")
        void verify_missingTtl_throwsIllegalStateException() {
            // given — 기존 collection drop 후 일반 collection 으로 재생성 (TTL 없음)
            final MongoDatabase db = mongoTemplate.getDb();
            try {
                db.getCollection(COLLECTION).drop();
            } catch (Exception e) {
                log.debug("collection drop 실패 (없으면 무시): {}", e.getMessage());
            }

            // 일반 collection 생성 (timeseries 옵션 없음)
            db.runCommand(new Document("create", COLLECTION));
            log.info("테스트용 일반 collection {} 생성 완료 (TTL 없음)", COLLECTION);

            // when / then — Time Series 가 아니므로 IllegalStateException
            // (collection 이 이미 존재하므로 자동 생성은 트리거되지 않고 옵션 검증에서 fail-fast)
            assertThatThrownBy(() -> collectionInitializer.ensureCollection())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Time Series");

            // cleanup — Time Series collection 으로 복구
            db.getCollection(COLLECTION).drop();
            final Document timeseries = new Document("timeField", "observed_at")
                    .append("granularity", "seconds");
            db.runCommand(
                    new Document("create", COLLECTION)
                            .append("timeseries", timeseries)
                            .append("expireAfterSeconds", VALID_TTL_SEC)
            );
        }
    }
}
