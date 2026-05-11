package kr.echoturtle.notification.api.dto;

/**
 * 알림 수신 설정 변경 요청 DTO.
 *
 * @param raidEventsEnabled 레이드 이벤트 수신 여부
 * @param chatEventsEnabled 채팅 이벤트 수신 여부
 * @param systemEnabled     시스템 알림 수신 여부
 * @since 2026-05-10
 */
public record PreferenceUpdateRequest(
        boolean raidEventsEnabled,
        boolean chatEventsEnabled,
        boolean systemEnabled
) {}
