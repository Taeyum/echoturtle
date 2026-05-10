package kr.echoturtle.notification.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.notification.domain.Notification;

/**
 * 알림 응답 DTO.
 *
 * @param id               알림 ID
 * @param notificationType 알림 유형
 * @param title            알림 제목
 * @param body             알림 본문
 * @param actionUrl        클릭 시 이동할 URL (nullable)
 * @param read             읽음 여부
 * @param createdAt        생성 시각
 * @since 2026-05-10
 */
public record NotificationResponse(
        UUID id,
        String notificationType,
        String title,
        String body,
        String actionUrl,
        boolean read,
        OffsetDateTime createdAt
) {

    /**
     * {@link Notification} 엔티티로부터 응답 DTO를 생성한다.
     *
     * @param notification Notification 엔티티
     * @return 응답 DTO
     */
    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
            notification.getId(),
            notification.getNotificationType().name(),
            notification.getTitle(),
            notification.getBody(),
            notification.getActionUrl(),
            notification.isRead(),
            notification.getCreatedAt()
        );
    }
}
