package kr.echoturtle.monolithicapp.notification.infrastructure.websocket;

import kr.echoturtle.monolithicapp.notification.api.dto.NotificationDto;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;

public record NotificationRealtimeMessage(
        String eventType,
        NotificationDto notification
) {

    public static NotificationRealtimeMessage created(final NotificationCreatedEvent event) {
        return new NotificationRealtimeMessage(
                "NOTIFICATION_CREATED",
                new NotificationDto(
                        event.notificationId(),
                        event.type().name(),
                        event.title(),
                        event.body(),
                        event.linkUrl(),
                        event.readAt() != null,
                        event.readAt(),
                        event.createdAt()
                )
        );
    }
}
