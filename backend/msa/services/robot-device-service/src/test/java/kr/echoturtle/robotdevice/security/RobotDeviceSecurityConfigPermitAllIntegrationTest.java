package kr.echoturtle.robotdevice.security;

import kr.echoturtle.robotdevice.config.SecurityConfig;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * robot-device-service endpoint 보안 설정을 검증하는 통합 테스트.
 *
 * <p>실제 {@link SecurityConfig} 를 로드하여 controller intent 와 보안 설정이 정합한지
 * 회귀 방지 목적으로 검증한다.</p>
 * <ul>
 *   <li>로봇 디바이스 공개 endpoint: anonymous 접근 허용 (401/403 반환 안 함)</li>
 *   <li>admin command endpoint: anonymous 접근 시 401/403 을 반환해야 한다</li>
 * </ul>
 *
 * <p>Testcontainers PostgreSQL 16 + Apache Kafka 4.1.2 컨테이너를 정적으로 공유하여 사용한다.</p>
 *
 * @since 2026-05-18
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@Tag("integration")
@ActiveProfiles("local")
@DisplayName("RobotDeviceService endpoint 인증 허용 통합 테스트")
class RobotDeviceSecurityConfigPermitAllIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16"))
            .withDatabaseName("turtle_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .withReuse(true);

    @Container
    @SuppressWarnings("resource")
    static final KafkaContainer KAFKA = new KafkaContainer(
            DockerImageName.parse("apache/kafka:4.1.2"))
            .withReuse(true);

    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=robot_device&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.schemas", () -> "robot_device");
        registry.add("spring.flyway.default-schema", () -> "robot_device");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "robot_device");
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.cloud.compatibility-verifier.enabled", () -> "false");
        registry.add("spring.cloud.discovery.enabled", () -> "false");
        registry.add("eureka.client.enabled", () -> "false");
        // OutboxPublisher 빈 등록을 위해 kafka.producer + outbox 모두 활성화 필요
        // (RobotDeviceCommandService 가 OutboxPublisher 를 직접 주입받음)
        registry.add("echoturtle.event.kafka.producer.enabled", () -> "true");
        registry.add("echoturtle.event.outbox.enabled", () -> "true");
        registry.add("echoturtle.event.outbox.fixed-delay", () -> "3600000");
        registry.add("echoturtle.common.infra.scheduling.enabled", () -> "false");
        registry.add("echoturtle.security.trusted-header-stripping.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    // ─── Happy: GET endpoint ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 로봇 디바이스 GET anonymous — 401/403 아님")
    class GetEndpoints {

        @Test
        @DisplayName("GET /api/v1/robot-devices — anonymous 접근 시 401/403 반환 안 함")
        void findAll_anonymous_notUnauthorized() throws Exception {
            mockMvc.perform(get("/api/v1/robot-devices"))
                    .andExpect(status().is(not401or403()));
        }

        @Test
        @DisplayName("GET /api/v1/robot-devices/{deviceId} — anonymous 접근 시 401/403 반환 안 함")
        void findById_anonymous_notUnauthorized() throws Exception {
            final String deviceId = "00000000-0000-0000-0000-000000000001";
            mockMvc.perform(get("/api/v1/robot-devices/{deviceId}", deviceId))
                    .andExpect(status().is(not401or403()));
        }
    }

    // ─── Happy: POST/PATCH endpoint ─────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 로봇 디바이스 쓰기 endpoint anonymous — 401/403 아님")
    class WriteEndpoints {

        @Test
        @DisplayName("POST /api/v1/robot-devices — anonymous 접근 시 401/403 반환 안 함")
        void register_anonymous_notUnauthorized() throws Exception {
            final String validBody = """
                    {"robotCode":"TURTLE-TEST","serialNumber":"SN-TEST-001","name":"테스트로봇"}
                    """;
            mockMvc.perform(post("/api/v1/robot-devices")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(validBody))
                    .andExpect(status().is(not401or403()));
        }

        @Test
        @DisplayName("PATCH /api/v1/robot-devices/{deviceId}/status — anonymous 접근 시 401/403 반환 안 함")
        void changeStatus_anonymous_notUnauthorized() throws Exception {
            final String deviceId = "00000000-0000-0000-0000-000000000001";
            final String validBody = """
                    {"status":"IDLE"}
                    """;
            mockMvc.perform(patch("/api/v1/robot-devices/{deviceId}/status", deviceId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(validBody))
                    .andExpect(status().is(not401or403()));
        }
    }

    // ─── Negative: admin command endpoint 인증 강제 ─────────────────────────────

    @Nested
    @DisplayName("Negative: admin command endpoint — anonymous 는 401/403 을 받아야 한다")
    class AdminCommandEndpoints {

        @Test
        @DisplayName("POST /api/v1/admin/robots/{robotId}/commands — anonymous 접근 시 401 또는 403 반환")
        void sendCommand_anonymous_returns401or403() throws Exception {
            final String body = """
                    {"command":"STOP"}
                    """;
            mockMvc.perform(post("/api/v1/admin/robots/TURTLE-001/commands")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().is(Matchers.anyOf(
                            Matchers.is(401),
                            Matchers.is(403)
                    )));
        }
    }

    /**
     * 401/403 이 아닌 상태코드 Matcher 를 반환한다.
     *
     * <p>SecurityConfig permitAll 에 의해 anonymous 요청이 통과되면 200/201/404/400/409 등을 반환하며,
     * 401/403 이 반환되면 permitAll 설정 누락으로 판단한다.</p>
     *
     * @return 401/403 이 아닌 상태코드에 대한 Hamcrest Matcher
     */
    private static org.hamcrest.Matcher<Integer> not401or403() {
        return Matchers.not(
                Matchers.anyOf(
                        Matchers.is(401),
                        Matchers.is(403)
                )
        );
    }
}
