package kr.echoturtle.notification.api;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/**
 * 알림 수신 환경설정 PATCH 요청 DTO.
 *
 * <p>변경할 필드만 포함하면 된다. 지원 필드 목록은
 * {@link kr.echoturtle.notification.domain.NotificationPreferenceField} 를 참조한다.
 * 지원하지 않는 키, null 값, boolean 이 아닌 값은 서비스 레이어에서 거부된다.</p>
 *
 * @param fields 변경할 환경설정 필드 맵 (camelCase 키 → boolean JsonNode)
 * @since 2026-05-17
 */
public record NotificationPreferencePatchRequest(
        Map<String, JsonNode> fields
) {
}
