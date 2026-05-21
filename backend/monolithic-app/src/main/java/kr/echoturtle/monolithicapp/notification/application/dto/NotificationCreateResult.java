package kr.echoturtle.monolithicapp.notification.application.dto;

import java.util.UUID;

/**
 * 관리자 알림 생성 결과.
 *
 * @param notificationId 생성된 알림 ID (dedup 충돌이면 null)
 * @param created        신규 생성 여부
 * @since 2026-05-07
 */
public record NotificationCreateResult(
        UUID notificationId,
        boolean created
) {
}
