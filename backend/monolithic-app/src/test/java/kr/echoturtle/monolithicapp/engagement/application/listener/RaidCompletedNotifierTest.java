package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.engagement.event.RaidCompletedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

@ExtendWith(MockitoExtension.class)
class RaidCompletedNotifierTest {

    @Mock
    private RaidEndNotificationSender raidEndNotificationSender;

    @Test
    void onRaidCompleted_continuesWhenSingleRecipientFails() {
        final UUID raidId = UUID.randomUUID();
        final UUID firstUserId = UUID.randomUUID();
        final UUID failedUserId = UUID.randomUUID();
        final UUID lastUserId = UUID.randomUUID();
        final RaidCompletedNotifier notifier = new RaidCompletedNotifier(this.raidEndNotificationSender);
        willThrow(new IllegalStateException("notification failed"))
                .given(this.raidEndNotificationSender)
                .send(raidId, failedUserId);

        notifier.onRaidCompleted(new RaidCompletedEvent(
                raidId,
                OffsetDateTime.parse("2026-05-06T00:30:00Z"),
                List.of(firstUserId, failedUserId, lastUserId)
        ));

        then(this.raidEndNotificationSender).should().send(raidId, firstUserId);
        then(this.raidEndNotificationSender).should().send(raidId, failedUserId);
        then(this.raidEndNotificationSender).should().send(raidId, lastUserId);
    }
}
