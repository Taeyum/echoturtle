package kr.echoturtle.monolithicapp.engagement.application.listener;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RaidEndNotificationSender {

    private final NotificationProducerPort notificationProducerPort;

    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 5)
    public void send(final UUID raidId, final UUID participantUserId) {
        this.notificationProducerPort.createRaidEnd(raidId, participantUserId);
    }
}
