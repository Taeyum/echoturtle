package kr.echoturtle.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * notification-service Spring Boot 진입점.
 *
 * <p>Web Push 전용 MSA 서비스다. monolithic-app 의 PushSubscription 도메인 / API / sender 스택을
 * 이전받는 destination 역할을 한다. 본 Story 시점에는 부트스트랩만 보유하며, 후속 Story 03/04/05 에서
 * 도메인 / API / Kafka consumer 가 단계적으로 이전된다.</p>
 *
 * @since 2026-05-16
 */
@SpringBootApplication
@EnableDiscoveryClient
public class NotificationServiceApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args 커맨드라인 인수
     */
    public static void main(final String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
    }
}
