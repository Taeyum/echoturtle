package kr.echoturtle.chatmedia.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.OutboxRepository;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

import static org.mockito.Mockito.mock;

/**
 * 통합 테스트에서 Outbox 관련 빈이 없는 경우를 위한 테스트 설정.
 *
 * <p>outbox.enabled=false 프로파일에서 {@link OutboxPublisher} 가 자동 등록되지 않으므로
 * mock 빈으로 대체한다. {@link kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher}
 * 의존성 주입 실패를 방지한다.</p>
 *
 * @since 2026-05-12
 */
@TestConfiguration
public class TestOutboxConfig {

    /**
     * 통합 테스트 전용 OutboxPublisher mock 빈을 등록한다.
     *
     * @return mock {@link OutboxPublisher}
     */
    @Bean
    public OutboxPublisher outboxPublisher(final ObjectMapper objectMapper) {
        final OutboxRepository mockRepo = mock(OutboxRepository.class);
        return new OutboxPublisher(mockRepo, objectMapper, Clock.systemUTC());
    }
}
