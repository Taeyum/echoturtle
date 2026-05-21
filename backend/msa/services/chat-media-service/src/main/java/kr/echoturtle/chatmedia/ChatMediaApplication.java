package kr.echoturtle.chatmedia;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * chat-media-service Spring Boot 애플리케이션 진입점.
 *
 * <p>사진 S3 presign · confirm · trash_photos 연계 및 채팅 미디어 도메인을
 * 단독으로 소유하는 MSA 서비스다.</p>
 *
 * <p>{@code @EnableScheduling} — {@link kr.echoturtle.common.event.PollingOutboxRelay}
 * outbox relay 를 주기 실행한다.</p>
 *
 * <p>{@code @EnableAsync} — {@link kr.echoturtle.chatmedia.infrastructure.websocket.WebSocketBroadcaster}
 * 의 {@code @Async @EventListener} broadcast 를 비동기 처리한다.</p>
 *
 * <p>JPA Auditing은 별도 JpaConfig에서 활성화한다 —
 * {@code @DataJpaTest} 슬라이스 테스트와의 빈 충돌을 방지하기 위해 분리한다.</p>
 *
 * @since 2026-05-11
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
@EnableAsync
@ConfigurationPropertiesScan
public class ChatMediaApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args 커맨드라인 인수
     */
    public static void main(final String[] args) {
        SpringApplication.run(ChatMediaApplication.class, args);
    }
}
