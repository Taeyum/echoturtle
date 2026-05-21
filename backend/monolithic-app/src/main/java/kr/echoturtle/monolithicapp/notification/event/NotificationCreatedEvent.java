package kr.echoturtle.monolithicapp.notification.event;

import java.time.OffsetDateTime;
import java.util.UUID;

public record NotificationCreatedEvent(
        UUID notificationId,
        UUID userId,
        String type,
        String title,
        String body,
        String linkUrl,
        OffsetDateTime readAt,
        OffsetDateTime createdAt,
        String dedupKey,
        String traceId
) {}
