package kr.echoturtle.notification;

import static org.assertj.core.api.Assertions.assertThat;

import kr.echoturtle.notification.domain.PushSubscriptionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * notification-service 부트 + {@code /actuator/health} UP smoke 테스트.
 *
 * <p>DataSource / JPA / Flyway / Kafka producer-consumer / Mongo 는 모두 `application-test.yml` 의
 * AutoConfig exclude 로 비활성화된 상태에서 부트스트랩 smoke 만 검증한다.
 * 실제 DB / Kafka / Mongo wire-up 은 후속 도메인 작업의 Testcontainers 통합 테스트에서 다룬다.</p>
 *
 * @since 2026-05-16
 */
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {
            "eureka.client.enabled=false",
            "spring.cloud.discovery.enabled=false",
            "spring.cloud.compatibility-verifier.enabled=false"
        }
)
@ActiveProfiles("test")
@Tag("smoke")
@DisplayName("notification-service 애플리케이션 smoke 테스트")
class HealthSmokeTest {

    /** DataSource 가 exclude 된 smoke 환경에서 인프라 빈 주입 실패를 방지하기 위해 mock 처리한다. */
    @MockitoBean
    private PushSubscriptionRepository pushSubscriptionRepository;

    /** DataSource exclude 환경에서 NotificationAdminService 의존성 주입 실패를 방지한다. */
    @MockitoBean
    private kr.echoturtle.notification.infrastructure.persistence.NotificationJpaRepository notificationJpaRepository;

    /** DataSource exclude 환경에서 NotificationPreferenceService 의존성 주입 실패를 방지한다. */
    @MockitoBean
    private kr.echoturtle.notification.infrastructure.persistence.NotificationPreferenceJpaRepository notificationPreferenceJpaRepository;

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @DisplayName("Happy: 컨텍스트 로드 — 모든 빈이 정상 등록된다")
    void contextLoads() {
        // 컨텍스트가 로드되면 테스트 자체가 성공한다
    }

    @Test
    @DisplayName("Happy: actuator /health 응답이 UP 상태다")
    void actuatorHealth_returns_UP() {
        // given
        String url = "http://localhost:" + this.port + "/actuator/health";

        // when
        ResponseEntity<String> response = this.restTemplate.getForEntity(url, String.class);

        // then
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).contains("UP");
    }
}
