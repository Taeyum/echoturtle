package kr.echoturtle.robotdevice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * robot-device-service Spring Boot 애플리케이션 진입점.
 *
 * <p>로봇 디바이스 SoR(Source of Record) 서비스. 디바이스 등록, 상태 조회,
 * MQTT 텔레메트리 소비 및 Kafka 이벤트 발행을 담당한다.</p>
 *
 * <p>JPA Auditing({@code @EnableJpaAuditing})은 {@link kr.echoturtle.robotdevice.config.JpaConfig}에서
 * 활성화한다 — {@code @DataJpaTest} 슬라이스 테스트와의 빈 충돌 방지를 위해 분리한다.</p>
 *
 * <p>{@code @EnableScheduling} — {@link kr.echoturtle.common.event.PollingOutboxRelay}
 * Outbox 폴링 스케줄러 활성화.</p>
 *
 * @since 2026-05-10
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
public class RobotDeviceServiceApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args 커맨드라인 인수
     */
    public static void main(final String[] args) {
        SpringApplication.run(RobotDeviceServiceApplication.class, args);
    }
}
