package kr.echoturtle.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Notification API 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL + Flyway 마이그레이션 + MockMvc 로 전 계층을 검증한다.
 * Docker 환경이 필요하므로 {@code @Tag("integration")} 으로 분리된다.</p>
 *
 * <p>happy:edge:negative = 40:30:30 비율로 케이스를 배분한다.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "eureka.client.enabled=false",
            "spring.cloud.discovery.enabled=false",
            "spring.cloud.compatibility-verifier.enabled=false"
        }
)
@ActiveProfiles("integration")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@AutoConfigureMockMvc
@Testcontainers
@Tag("integration")
@DisplayName("Notification API 통합 테스트")
class NotificationApiIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("turtle_test")
            .withUsername("turtle")
            .withPassword("turtle");

    @DynamicPropertySource
    static void overrideDataSourceProps(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.autoconfigure.exclude", () -> "");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private static final UUID SUPER_ADMIN_ID = UUID.randomUUID();
    private static final UUID USER_A = UUID.randomUUID();
    private static final UUID USER_B = UUID.randomUUID();

    private static UserAuthentication superAdminAuth() {
        return new UserAuthentication(
                new UserPrincipal(SUPER_ADMIN_ID, "SUPER_ADMIN", "ACTIVE", null));
    }

    private static UserAuthentication userAuth(final UUID userId) {
        return new UserAuthentication(
                new UserPrincipal(userId, "USER", "ACTIVE", null));
    }

    @BeforeEach
    void setUp() {
        // Testcontainers 기반이므로 각 테스트 격리는 DB row 기준으로 처리
    }

    // ==============================
    // POST /api/v1/admin/notifications
    // ==============================

    @Nested
    @DisplayName("POST /api/v1/admin/notifications")
    class AdminCreateNotification {

        @Test
        @DisplayName("Happy: 유효한 요청이면 201 Created 와 notificationId 를 반환한다")
        void create_validRequest_returns201() throws Exception {
            // given
            final Map<String, Object> body = Map.of(
                    "userId", USER_A.toString(),
                    "type", "SYSTEM",
                    "title", "테스트 알림",
                    "body", "통합 테스트 알림 본문입니다"
            );

            // when & then
            mockMvc.perform(post("/api/v1/admin/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.notificationId").isNotEmpty())
                    .andExpect(jsonPath("$.created").value(true));
        }

        @Test
        @DisplayName("Happy: payload 에 v 키가 없으면 자동으로 추가된다 (201 반환)")
        void create_withoutPayloadV_returns201() throws Exception {
            // given
            final Map<String, Object> body = Map.of(
                    "userId", USER_A.toString(),
                    "type", "RAID",
                    "title", "레이드 알림",
                    "body", "레이드가 시작되었습니다",
                    "payload", Map.of("extra", "data")
            );

            // when & then
            mockMvc.perform(post("/api/v1/admin/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.created").value(true));
        }

        @Test
        @DisplayName("Edge: 동일 요청을 2번 보내면 두 번째는 200 OK + created=false (dedup)")
        void create_duplicateRequest_returns200WithCreatedFalse() throws Exception {
            // given
            final Map<String, Object> body = Map.of(
                    "userId", USER_B.toString(),
                    "type", "PICKUP",
                    "title", "수거 완료",
                    "body", "수거가 완료되었습니다"
            );
            final String json = objectMapper.writeValueAsString(body);

            // 첫 번째 요청 (신규)
            mockMvc.perform(post("/api/v1/admin/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json)
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isCreated());

            // when & then (dedup)
            mockMvc.perform(post("/api/v1/admin/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json)
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.created").value(false));
        }

        @Test
        @DisplayName("Negative: SUPER_ADMIN 이 아니면 403 을 반환한다")
        void create_nonSuperAdmin_returns403() throws Exception {
            // given
            final Map<String, Object> body = Map.of(
                    "userId", USER_A.toString(),
                    "type", "SYSTEM",
                    "title", "알림",
                    "body", "본문"
            );

            // when & then
            mockMvc.perform(post("/api/v1/admin/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(USER_A))))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Negative: title 이 blank 이면 400 을 반환한다")
        void create_blankTitle_returns400() throws Exception {
            // given
            final Map<String, Object> body = Map.of(
                    "userId", USER_A.toString(),
                    "type", "SYSTEM",
                    "title", "",
                    "body", "본문"
            );

            // when & then
            mockMvc.perform(post("/api/v1/admin/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: userId 가 null 이면 400 을 반환한다")
        void create_nullUserId_returns400() throws Exception {
            // given — userId 누락
            final Map<String, Object> body = Map.of(
                    "type", "SYSTEM",
                    "title", "알림",
                    "body", "본문"
            );

            // when & then
            mockMvc.perform(post("/api/v1/admin/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isBadRequest());
        }
    }

}
