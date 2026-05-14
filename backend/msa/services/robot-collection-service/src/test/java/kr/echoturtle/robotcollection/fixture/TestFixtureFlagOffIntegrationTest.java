package kr.echoturtle.robotcollection.fixture;

import kr.echoturtle.robotcollection.infrastructure.kafka.CollectionRecordedFixturePublisher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * test-fixture flag=false 및 프로파일 격리 감사 통합 테스트.
 *
 * <p>integration 프로파일(local 미포함) + flag 기본값(false) 조건에서
 * {@code TestFixturePublishController} 와 {@code CollectionRecordedFixturePublisher} Bean 이
 * 생성되지 않음을 검증한다.</p>
 *
 * <p>{@code /internal/test-fixture/**} 엔드포인트가 404 로 응답함을 확인하여
 * 비로컬 환경에서 완전한 격리를 보장한다.</p>
 *
 * @since 2026-05-14
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("integration")
@Tag("integration")
@DisplayName("TestFixture flag-off 및 프로파일 감사 통합 테스트")
class TestFixtureFlagOffIntegrationTest {

    /**
     * PostGIS extension 이 포함된 postgis/postgis 이미지를 사용한다.
     */
    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("turtle_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .withInitScript("db/init/00_postgis_extension.sql")
            .withReuse(true);

    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                pg.getJdbcUrl() + "?currentSchema=robot_collection&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", pg::getUsername);
        registry.add("spring.datasource.password", pg::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    // ---------------------------------------------------------------------------
    // Negative: 비로컬 프로파일 Bean 감사 (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative: integration 프로파일에서 픽스처 Bean 미생성 감사")
    class ProfileAudit {

        @Test
        @DisplayName("integration 프로파일에서 CollectionRecordedFixturePublisher Bean 이 존재하지 않는다")
        void 픽스처_publisher_bean_미생성() {
            // integration profile: @Profile("local") 조건 불충족 → Bean 미생성
            final boolean exists = applicationContext.getBeanNamesForType(
                    CollectionRecordedFixturePublisher.class).length > 0;
            assertThat(exists).isFalse();
        }

        @Test
        @DisplayName("integration 프로파일에서 TestFixturePublishController Bean 이 존재하지 않는다")
        void 픽스처_controller_bean_미생성() {
            // integration profile: @Profile("local") 조건 불충족 → Bean 미생성
            final boolean exists = applicationContext.getBeanNamesForType(
                    kr.echoturtle.robotcollection.api.TestFixturePublishController.class).length > 0;
            assertThat(exists).isFalse();
        }

        @Test
        @DisplayName("POST /internal/test-fixture/collections/publish-recorded 는 404 로 응답한다")
        void 픽스처_엔드포인트_404() throws Exception {
            // Controller Bean 미생성이므로 endpoint 가 존재하지 않아 404
            final String body = """
                    {
                      "deviceId": "%s",
                      "trashType": "PLASTIC",
                      "recordedAt": "%s"
                    }
                    """.formatted(UUID.randomUUID(), OffsetDateTime.now());

            mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound());
        }
    }
}
