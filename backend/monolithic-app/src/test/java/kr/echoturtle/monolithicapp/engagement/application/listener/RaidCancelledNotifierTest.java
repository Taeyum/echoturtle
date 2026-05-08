package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.event.RaidCancelledEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class RaidCancelledNotifierTest {

    @Mock
    private RaidCancelledNotificationSender raidCancelledNotificationSender;

    @InjectMocks
    private RaidCancelledNotifier raidCancelledNotifier;

    @Nested
    @DisplayName("onRaidCancelled")
    class OnRaidCancelled {

        @Test
        @DisplayName("모든 참여자에게 취소 알림을 발송한다")
        void sendsNotificationToAllParticipants() {
            final UUID raidId = UUID.randomUUID();
            final UUID user1 = UUID.randomUUID();
            final UUID user2 = UUID.randomUUID();
            final RaidCancelledEvent event = new RaidCancelledEvent(raidId, OffsetDateTime.now(), List.of(user1, user2));

            raidCancelledNotifier.onRaidCancelled(event);

            then(raidCancelledNotificationSender).should().send(raidId, user1);
            then(raidCancelledNotificationSender).should().send(raidId, user2);
        }

        @Test
        @DisplayName("한 명 발송 실패 시 나머지 참여자에게도 계속 발송한다")
        void continuesWhenSingleRecipientFails() {
            final UUID raidId = UUID.randomUUID();
            final UUID failedUser = UUID.randomUUID();
            final UUID successUser = UUID.randomUUID();
            willThrow(new RuntimeException("notification failed"))
                    .given(raidCancelledNotificationSender)
                    .send(raidId, failedUser);
            final RaidCancelledEvent event = new RaidCancelledEvent(
                    raidId, OffsetDateTime.now(), List.of(failedUser, successUser));

            raidCancelledNotifier.onRaidCancelled(event);

            then(raidCancelledNotificationSender).should().send(raidId, failedUser);
            then(raidCancelledNotificationSender).should().send(raidId, successUser);
        }

        @Test
        @DisplayName("참여자가 없으면 발송을 시도하지 않는다")
        void skipsWhenNoParticipants() {
            final UUID raidId = UUID.randomUUID();
            final RaidCancelledEvent event = new RaidCancelledEvent(raidId, OffsetDateTime.now(), List.of());

            raidCancelledNotifier.onRaidCancelled(event);

            then(raidCancelledNotificationSender).shouldHaveNoInteractions();
        }
    }
}
