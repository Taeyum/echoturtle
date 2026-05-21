package kr.echoturtle.monolithicapp.notification.infrastructure.websocket;

import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NotificationRealtimeMessage(
        String eventType,
        NotificationPayload notification
) {

    public static NotificationRealtimeMessage created(final NotificationCreatedEvent event) {
        return new NotificationRealtimeMessage(
                "NOTIFICATION_CREATED",
                new NotificationPayload(
                        event.notificationId(),
                        event.type(),
                        event.title(),
                        event.body(),
                        event.linkUrl(),
                        event.readAt() != null,
                        event.readAt(),
                        event.createdAt()
                )
        );
    }

    public record NotificationPayload(
            UUID notificationId,
            String type,
            String title,
            String body,
            String linkUrl,
            boolean isRead,
            OffsetDateTime readAt,
            OffsetDateTime createdAt
    ) {}
}
