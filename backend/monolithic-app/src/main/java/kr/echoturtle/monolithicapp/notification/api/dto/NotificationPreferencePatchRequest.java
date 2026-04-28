package kr.echoturtle.monolithicapp.notification.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceField;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferencePatchCommand;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationQueryParameterException;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * 알림 토글 설정 부분 갱신 요청 DTO.
 *
 * <p>허용 키 4종 ({@code raidStartEnabled}, {@code pointsEarnedEnabled}, {@code raidEndEnabled}, {@code webPushEnabled})
 * 외의 키가 포함되거나 값이 null 또는 non-boolean이면 400을 반환한다.
 * 빈 body {@code {}}도 수정할 필드가 없으므로 400을 반환한다.</p>
 *
 * @param changes 검증된 필드별 boolean 변경 맵
 * @since 2026-04-28
 */
public record NotificationPreferencePatchRequest(
        Map<NotificationPreferenceField, Boolean> changes
) {

    private static final Set<String> ALLOWED_KEYS = Set.of(
            "raidStartEnabled",
            "pointsEarnedEnabled",
            "raidEndEnabled",
            "webPushEnabled"
    );

    /**
     * 원본 Map으로부터 요청 DTO를 생성하며 필드 유효성을 검증한다.
     *
     * <p>허용 키 외 키, null 값, non-boolean 값, 빈 맵 모두 거부한다.</p>
     *
     * @param raw 요청 본문 raw 맵 (key: 필드명, value: JsonNode)
     * @return 검증된 요청 DTO
     * @throws InvalidNotificationQueryParameterException 유효하지 않은 키/값 또는 빈 맵인 경우
     * @since 2026-04-28
     */
    public static NotificationPreferencePatchRequest from(final Map<String, JsonNode> raw) {
        if (raw == null || raw.isEmpty()) {
            throw new InvalidNotificationQueryParameterException("수정할 필드가 없습니다 (no fields to patch)");
        }

        final Map<NotificationPreferenceField, Boolean> changes = new EnumMap<>(NotificationPreferenceField.class);

        for (final Map.Entry<String, JsonNode> entry : raw.entrySet()) {
            final String key = entry.getKey();
            final JsonNode node = entry.getValue();

            if (!ALLOWED_KEYS.contains(key)) {
                throw new InvalidNotificationQueryParameterException(
                        "허용되지 않는 알림 설정 필드입니다: " + key);
            }
            if (node == null || node.isNull()) {
                throw new InvalidNotificationQueryParameterException(
                        "알림 설정 필드 값은 null일 수 없습니다: " + key);
            }
            if (!node.isBoolean()) {
                throw new InvalidNotificationQueryParameterException(
                        "알림 설정 필드 값은 boolean이어야 합니다: " + key + " = " + node);
            }

            changes.put(toField(key), node.booleanValue());
        }

        return new NotificationPreferencePatchRequest(changes);
    }

    /**
     * 검증된 요청 DTO를 application layer 커맨드로 변환한다.
     *
     * @return 알림 토글 부분 갱신 커맨드
     * @since 2026-04-28
     */
    public NotificationPreferencePatchCommand toCommand() {
        return new NotificationPreferencePatchCommand(Map.copyOf(this.changes));
    }

    private static NotificationPreferenceField toField(final String key) {
        return switch (key) {
            case "raidStartEnabled" -> NotificationPreferenceField.RAID_START;
            case "pointsEarnedEnabled" -> NotificationPreferenceField.POINTS_EARNED;
            case "raidEndEnabled" -> NotificationPreferenceField.RAID_END;
            case "webPushEnabled" -> NotificationPreferenceField.WEB_PUSH;
            default -> throw new InvalidNotificationQueryParameterException(
                    "허용되지 않는 알림 설정 필드입니다: " + key);
        };
    }
}
