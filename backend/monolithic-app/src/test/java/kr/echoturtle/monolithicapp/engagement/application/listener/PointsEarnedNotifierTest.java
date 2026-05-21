package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.event.PointsEarnedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class PointsEarnedNotifierTest {

    @Mock
    private PointsEarnedNotificationSender pointsEarnedNotificationSender;

    @InjectMocks
    private PointsEarnedNotifier pointsEarnedNotifier;

    @Nested
    @DisplayName("onPointsEarned")
    class OnPointsEarned {

        @Test
        @DisplayName("이벤트 수신 시 Sender에 발송을 위임한다")
        void delegatesToSender() {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final PointsEarnedEvent event = new PointsEarnedEvent(raidId, userId, 20, "PARTICIPATION_VERIFIED");

            pointsEarnedNotifier.onPointsEarned(event);

            then(pointsEarnedNotificationSender).should().send(raidId, userId, 20, "PARTICIPATION_VERIFIED");
        }

        @Test
        @DisplayName("Sender 예외 발생 시 전파하지 않고 경고 로그만 남긴다")
        void senderException_doesNotPropagate() {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final PointsEarnedEvent event = new PointsEarnedEvent(raidId, userId, 5, "PARTICIPATION_APPLIED");
            willThrow(new RuntimeException("notification service down"))
                    .given(pointsEarnedNotificationSender)
                    .send(raidId, userId, 5, "PARTICIPATION_APPLIED");

            // 예외 미전파 확인
            pointsEarnedNotifier.onPointsEarned(event);

            then(pointsEarnedNotificationSender).should().send(raidId, userId, 5, "PARTICIPATION_APPLIED");
        }
    }
}
