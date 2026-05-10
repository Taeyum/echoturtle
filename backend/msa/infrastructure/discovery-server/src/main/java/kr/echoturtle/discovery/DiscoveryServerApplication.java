package kr.echoturtle.discovery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;
import org.springframework.context.ApplicationListener;

import java.util.Arrays;

/**
 * Eureka Discovery Server 애플리케이션 진입점.
 *
 * <p>로컬 개발 환경 전용 서비스 디스커버리 서버를 시작한다.
 * 운영(k3s) 환경에서는 K3s 내장 DNS가 서비스 디스커버리를 담당하므로
 * 이 모듈은 {@code local} profile 에서만 활성화한다.
 *
 * <p>{@code local} profile 미지정 시 {@link ApplicationEnvironmentPreparedEvent} 리스너가
 * 기동을 즉시 중단한다(fail-fast).
 *
 * @since 0.0.1
 */
@SpringBootApplication
@EnableEurekaServer
public class DiscoveryServerApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * <p>local profile 이 활성화되지 않은 경우 {@link IllegalStateException} 을 발생시켜
     * 기동을 중단한다.
     *
     * @param args JVM 실행 인자
     */
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(DiscoveryServerApplication.class);
        app.addListeners((ApplicationListener<ApplicationEnvironmentPreparedEvent>) event -> {
            String[] profiles = event.getEnvironment().getActiveProfiles();
            if (profiles.length == 0 || !Arrays.asList(profiles).contains("local")) {
                throw new IllegalStateException(
                    "discovery-server 는 local profile 전용이다. "
                    + "-Dspring.profiles.active=local 또는 SPRING_PROFILES_ACTIVE=local 필수."
                );
            }
        });
        app.run(args);
    }
}
