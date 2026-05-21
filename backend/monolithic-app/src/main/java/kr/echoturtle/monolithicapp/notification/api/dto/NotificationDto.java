package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationView;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 단건 API 응답 DTO.
 *
 * @param notificationId 알림 식별자 (UUIDv7)
 * @param type           알림 유형 (UPPER_SNAKE_CASE)
 * @param title          알림 제목
 * @param body           알림 본문
 * @param linkUrl        클릭 시 이동 URL (null이면 비활성 카드)
 * @param isRead         읽음 여부 ({@code readAt IS NOT NULL}의 캐시)
 * @param readAt         최초 읽음 시각 (미읽음이면 null)
 * @param createdAt      생성 시각 (UTC)
 * @since 2026-04-28
 */
public record NotificationDto(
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
     * {@link NotificationView}로부터 API 응답 DTO를 생성한다.
     *
     * @param view 알림 단건 조회 뷰
     * @return API 응답 DTO
     * @since 2026-04-28
     */
    public static NotificationDto from(final NotificationView view) {
        return new NotificationDto(
                view.id(),
                view.type(),
                view.title(),
                view.body(),
                view.linkUrl(),
                view.readAt() != null,
                view.readAt(),
                view.createdAt()
        );
    }
}
