package kr.echoturtle.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Gateway Service 진입점.
 *
 * <p>Spring Cloud Gateway (WebFlux 기반) 로 외부 요청을 내부 마이크로서비스로 라우팅한다.
 * GlobalFilter 체인: CorrelationId → TrustedHeaderStripping → GuestContextResolver
 * → JwtAuth → (route) → GuestSessionIssue → GuestSessionInvalidation 순서로 실행된다.
 * 인증 컨텍스트 헤더(X-User-Id, X-User-Role, X-Account-State, X-Guest-Id)를 다운스트림에 주입한다.</p>
 *
 * <p>로컬 환경에서는 Eureka 기반 서비스 디스커버리를 사용하고,
 * 운영(prod) 환경에서는 K8s Service DNS를 통해 라우팅한다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootApplication
public class GatewayApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args 명령행 인수
     */
    public static void main(final String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
