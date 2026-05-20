package kr.echoturtle.notification.api;

import java.util.UUID;

/**
 * Admin 알림 생성 응답 DTO.
 *
 * <p>{@code created} 가 {@code true} 이면 신규 발송(201), {@code false} 이면 dedup 처리(200)를 의미한다.</p>
 *
 * @param notificationId 생성되거나 기존에 존재하던 알림 ID
 * @param created        신규 생성 여부; dedup 충돌이면 false
 * @since 2026-05-17
 */
public record CreateNotificationResponse(
        UUID notificationId,
        boolean created
) {
}
