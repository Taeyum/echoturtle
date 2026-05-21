package kr.echoturtle.notification.api.dto;

import kr.echoturtle.notification.domain.NotificationPreference;

/**
 * 알림 수신 설정 응답 DTO.
 *
 * @param raidEventsEnabled 레이드 이벤트 수신 여부
 * @param chatEventsEnabled 채팅 이벤트 수신 여부
 * @param systemEnabled     시스템 알림 수신 여부
 * @param webPushEnabled    Web Push 알림 수신 여부
 * @since 2026-05-10
 */
public record NotificationPreferenceResponse(
        boolean raidEventsEnabled,
        boolean chatEventsEnabled,
        boolean systemEnabled,
        boolean webPushEnabled
) {

    /**
     * {@link NotificationPreference} 엔티티로부터 응답 DTO를 생성한다.
     *
     * @param pref NotificationPreference 엔티티
     * @return 응답 DTO
     */
    public static NotificationPreferenceResponse from(NotificationPreference pref) {
        return new NotificationPreferenceResponse(
            pref.isRaidEventsEnabled(),
            pref.isChatEventsEnabled(),
            pref.isSystemEnabled(),
            pref.isWebPushEnabled()
        );
    }
}
