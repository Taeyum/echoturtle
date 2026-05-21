package kr.echoturtle.notification.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.notification.domain.Notification;

/**
 * 알림 응답 DTO — monolithic {@code NotificationDto} contract 정합.
 *
 * <p>frontend 는 monolithic schema 기반이라 필드명을 그대로 유지해야 한다.
 * {@code readAt} 은 monolithic 시점 컬럼 (읽음 시각) 인데 MSA Notification 도메인은
 * boolean {@code isRead} 만 보유하고 {@code read_at} 컬럼이 없어 현재는 {@code null}
 * 로 응답한다 (frontend mapper 는 {@code readAt} null 처리 가능).</p>
 *
 * @param notificationId 알림 식별자 (UUIDv7)
 * @param type           알림 유형 (UPPER_SNAKE_CASE)
 * @param title          알림 제목
 * @param body           알림 본문
 * @param linkUrl        클릭 시 이동 URL (nullable)
 * @param isRead         읽음 여부
 * @param readAt         최초 읽음 시각 (MSA 미보유 — null)
 * @param createdAt      생성 시각
 * @since 2026-05-10
 */
public record NotificationResponse(
        UUID notificationId,
        String type,
        String title,
        String body,
        String linkUrl,
        boolean isRead,
        OffsetDateTime readAt,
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
            null,
            notification.getCreatedAt()
        );
    }
}
