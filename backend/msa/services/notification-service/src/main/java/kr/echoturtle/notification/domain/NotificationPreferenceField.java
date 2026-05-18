package kr.echoturtle.notification.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * {@link NotificationPreference} 의 수정 가능한 boolean 토글 필드를 나타내는 열거형.
 *
 * <p>API 레이어에서 전달된 {@code Map<String, JsonNode>} 의 키를 화이트리스트 검증할 때 사용한다.
 * 지원되지 않는 키는 {@link kr.echoturtle.notification.common.InvalidNotificationQueryParameterException} 으로 거부된다.</p>
 *
 * @since 2026-05-17
 */
public enum NotificationPreferenceField {

    /** 레이드 알림 수신 여부 — {@code raidNotificationEnabled}. */
    RAID_NOTIFICATION_ENABLED("raidNotificationEnabled"),

    /** 수거 완료 알림 수신 여부 — {@code pickupNotificationEnabled}. */
    PICKUP_NOTIFICATION_ENABLED("pickupNotificationEnabled"),

    /** 리포트 알림 수신 여부 — {@code reportNotificationEnabled}. */
    REPORT_NOTIFICATION_ENABLED("reportNotificationEnabled"),

    /** 시스템 알림 수신 여부 — {@code systemNotificationEnabled}. */
    SYSTEM_NOTIFICATION_ENABLED("systemNotificationEnabled"),

    /** 마케팅 알림 수신 여부 — {@code marketingEnabled}. */
    MARKETING_ENABLED("marketingEnabled"),

    /** Web Push 전체 on/off — {@code pushNotificationEnabled}. */
    PUSH_NOTIFICATION_ENABLED("pushNotificationEnabled");

    private final String jsonKey;

    NotificationPreferenceField(final String jsonKey) {
        this.jsonKey = jsonKey;
    }

    /**
     * JSON 키 문자열을 반환한다.
     *
     * @return camelCase JSON 키
     * @since 2026-05-17
     */
    public String jsonKey() {
        return this.jsonKey;
    }

    /**
     * JSON 키로 해당 필드를 조회한다.
     *
     * @param key camelCase JSON 키
     * @return 매칭 결과; 없으면 {@code Optional.empty()}
     * @since 2026-05-17
     */
    public static Optional<NotificationPreferenceField> fromKey(final String key) {
        return Arrays.stream(values())
                .filter(f -> f.jsonKey.equals(key))
                .findFirst();
    }
}
