package kr.echoturtle.home;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * home-service 애플리케이션 smoke 테스트.
 *
 * <p>Spring Boot 컨텍스트 로드 성공과 actuator {@code /actuator/health} 엔드포인트의
 * {@code UP} 응답을 검증한다.</p>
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
@Tag("smoke")
@DisplayName("home-service 애플리케이션 smoke 테스트")
class HomeServiceApplicationTests {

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
    void health_endpoint_returns_up() {
        // given
        String url = "http://localhost:" + this.port + "/actuator/health";

        // when
        ResponseEntity<String> response = this.restTemplate.getForEntity(url, String.class);

        // then
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).contains("UP");
    }
}
