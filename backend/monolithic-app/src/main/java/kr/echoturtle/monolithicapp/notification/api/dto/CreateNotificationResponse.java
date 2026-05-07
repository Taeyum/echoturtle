package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateResult;

import java.util.UUID;

/**
 * 관리자 알림 생성 응답 DTO.
 *
 * @param notificationId 생성된 알림 ID (dedup 충돌이면 null)
 * @param created        신규 생성 여부
 * @since 2026-05-07
 */
public record CreateNotificationResponse(
        UUID notificationId,
        boolean created
) {

    /**
     * 생성 결과로부터 응답 DTO를 생성한다.
     *
     * @param result 생성 결과
     * @return 응답 DTO
     * @since 2026-05-07
     */
    public static CreateNotificationResponse from(final NotificationCreateResult result) {
        return new CreateNotificationResponse(result.notificationId(), result.created());
    }
}
