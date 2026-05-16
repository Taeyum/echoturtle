package kr.echoturtle.notification.api.dto;

/**
 * 알림 수신 설정 부분 변경 요청 DTO.
 *
 * <p>각 필드는 {@code null} 이면 변경 없음을 의미한다.
 * 요청 본문에 포함된 필드만 변경되는 partial PATCH 패턴을 따른다.</p>
 *
 * @param raidEventsEnabled 레이드 이벤트 수신 여부 (null 이면 변경 없음)
 * @param chatEventsEnabled 채팅 이벤트 수신 여부 (null 이면 변경 없음)
 * @param systemEnabled     시스템 알림 수신 여부 (null 이면 변경 없음)
 * @param webPushEnabled    Web Push 알림 수신 여부 (null 이면 변경 없음)
 * @since 2026-05-16
 */
public record NotificationPreferencePatchRequest(
        Boolean raidEventsEnabled,
        Boolean chatEventsEnabled,
        Boolean systemEnabled,
        Boolean webPushEnabled
) {}
