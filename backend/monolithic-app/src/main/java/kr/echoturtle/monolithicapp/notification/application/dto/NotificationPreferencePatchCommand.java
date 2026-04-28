package kr.echoturtle.monolithicapp.notification.application.dto;

import java.util.Map;

/**
 * 알림 토글 부분 갱신 커맨드.
 *
 * <p>빈 맵은 컨트롤러에서 검증하여 거부한다.
 * null value는 허용하지 않는다.</p>
 *
 * @param changes 변경할 필드와 값의 맵 (key: NotificationPreferenceField, value: Boolean)
 * @since 2026-04-28
 */
public record NotificationPreferencePatchCommand(
        Map<NotificationPreferenceField, Boolean> changes
) {
}
