package kr.echoturtle.monolithicapp.notification.application.dto;

import kr.echoturtle.monolithicapp.notification.domain.Notification;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 단건 조회 응답 DTO.
 *
 * @param id        알림 ID
 * @param type      알림 유형 문자열
 * @param title     알림 제목
 * @param body      알림 본문
 * @param linkUrl   연결 URL (nullable)
 * @param readAt    읽음 처리 시각 (nullable — null이면 미읽음)
 * @param createdAt 생성 시각
 * @since 2026-04-28
 */
public record NotificationView(
        UUID id,
        String type,
        String title,
        String body,
        String linkUrl,
        OffsetDateTime readAt,
        OffsetDateTime createdAt
) {

    /**
     * Notification 엔티티로부터 뷰 객체를 생성한다.
     *
     * @param notification 알림 엔티티
     * @return NotificationView 인스턴스
     * @since 2026-04-28
     */
    public static NotificationView from(final Notification notification) {
        return new NotificationView(
                notification.getId(),
                notification.getType().name(),
                notification.getTitle(),
                notification.getBody(),
                notification.getLinkUrl(),
                notification.getReadAt(),
                notification.getCreatedAt()
        );
    }
}
