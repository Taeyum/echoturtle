package kr.echoturtle.monolithicapp.notification.event;

import kr.echoturtle.monolithicapp.notification.domain.Notification;
import kr.echoturtle.monolithicapp.notification.domain.NotificationType;
import org.slf4j.MDC;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NotificationCreatedEvent(
        UUID notificationId,
        UUID userId,
        NotificationType type,
        String title,
        String body,
        String linkUrl,
        OffsetDateTime readAt,
        OffsetDateTime createdAt,
        String dedupKey,
        String traceId
) {

    public static NotificationCreatedEvent from(final Notification notification) {
        return new NotificationCreatedEvent(
                notification.getId(),
                notification.getUserId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getLinkUrl(),
                notification.getReadAt(),
                notification.getCreatedAt(),
                notification.getDedupKey(),
                MDC.get("traceId")
        );
    }
}
