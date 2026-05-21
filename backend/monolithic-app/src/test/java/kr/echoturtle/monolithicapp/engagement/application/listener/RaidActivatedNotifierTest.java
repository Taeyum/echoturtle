package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.event.RaidActivatedEvent;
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
class RaidActivatedNotifierTest {

    @Mock
    private RaidStartNotificationSender raidStartNotificationSender;

    @InjectMocks
    private RaidActivatedNotifier raidActivatedNotifier;

    @Nested
    @DisplayName("onRaidActivated")
    class OnRaidActivated {

        @Test
        @DisplayName("등록된 모든 참여자에게 시작 알림을 발송한다")
        void sendsNotificationToAllParticipants() {
            final UUID raidId = UUID.randomUUID();
            final UUID user1 = UUID.randomUUID();
            final UUID user2 = UUID.randomUUID();
            final RaidActivatedEvent event = new RaidActivatedEvent(raidId, OffsetDateTime.now(), List.of(user1, user2));

            raidActivatedNotifier.onRaidActivated(event);

            then(raidStartNotificationSender).should().send(raidId, user1);
            then(raidStartNotificationSender).should().send(raidId, user2);
        }

        @Test
        @DisplayName("한 명 발송 실패 시 나머지 참여자에게도 계속 발송한다")
        void continuesWhenSingleRecipientFails() {
            final UUID raidId = UUID.randomUUID();
            final UUID failedUser = UUID.randomUUID();
            final UUID successUser = UUID.randomUUID();
            willThrow(new RuntimeException("notification failed"))
                    .given(raidStartNotificationSender)
                    .send(raidId, failedUser);
            final RaidActivatedEvent event = new RaidActivatedEvent(
                    raidId, OffsetDateTime.now(), List.of(failedUser, successUser));

            raidActivatedNotifier.onRaidActivated(event);

            then(raidStartNotificationSender).should().send(raidId, failedUser);
            then(raidStartNotificationSender).should().send(raidId, successUser);
        }

        @Test
        @DisplayName("참여자가 없으면 발송을 시도하지 않는다")
        void skipsWhenNoParticipants() {
            final UUID raidId = UUID.randomUUID();
            final RaidActivatedEvent event = new RaidActivatedEvent(raidId, OffsetDateTime.now(), List.of());

            raidActivatedNotifier.onRaidActivated(event);

            then(raidStartNotificationSender).shouldHaveNoInteractions();
        }
    }
}
