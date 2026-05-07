package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

/**
 * WebPushNotificationListener 단위 테스트.
 *
 * <p>AFTER_COMMIT 리스너의 예외 격리 동작을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
class WebPushNotificationListenerTest {

    @Mock
    private WebPushFanoutService webPushFanoutService;

    @InjectMocks
    private WebPushNotificationListener listener;

    private static NotificationCreatedEvent sampleEvent() {
        return new NotificationCreatedEvent(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("00000000-0000-0000-0000-000000000002"),
                "RAID_END",
                "레이드 종료",
                "획득 포인트: 100P",
                "/raids/abc/result",
                null,
                OffsetDateTime.now(),
                "dedup-key-1",
                "trace-1"
        );
    }

    @Nested
    @DisplayName("정상 동작")
    class NormalOperation {

        @Test
        @DisplayName("이벤트 수신 시 fanOut 을 위임한다")
        void delegatesToFanOut() {
            final NotificationCreatedEvent event = sampleEvent();

            listener.on(event);

            then(webPushFanoutService).should().fanOut(event);
        }
    }

    @Nested
    @DisplayName("예외 격리")
    class ExceptionIsolation {

        @Test
        @DisplayName("fanOut 에서 예외가 발생해도 caller 에게 전파하지 않는다")
        void suppressFanOutException() {
            final NotificationCreatedEvent event = sampleEvent();
            willThrow(new RuntimeException("push provider unavailable"))
                    .given(webPushFanoutService).fanOut(event);

            assertThatNoException().isThrownBy(() -> listener.on(event));
        }
    }
}
