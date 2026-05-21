package kr.echoturtle.monolithicapp.notification.api.dto;

import com.fasterxml.jackson.databind.JsonNode;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceField;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferencePatchCommand;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationQueryParameterException;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

public record NotificationPreferencePatchRequest(
        Map<NotificationPreferenceField, Boolean> changes
) {

    private static final Set<String> ALLOWED_KEYS = Set.of(
            "raidStartEnabled",
            "raidCancelledEnabled",
            "participationApprovedEnabled",
            "pointsEarnedEnabled",
            "raidEndEnabled",
            "webPushEnabled"
    );

    public static NotificationPreferencePatchRequest from(final Map<String, JsonNode> raw) {
        if (raw == null || raw.isEmpty()) {
            throw new InvalidNotificationQueryParameterException("no fields to patch");
        }

        final Map<NotificationPreferenceField, Boolean> changes = new EnumMap<>(NotificationPreferenceField.class);

        for (final Map.Entry<String, JsonNode> entry : raw.entrySet()) {
            final String key = entry.getKey();
            final JsonNode node = entry.getValue();

            if (!ALLOWED_KEYS.contains(key)) {
                throw new InvalidNotificationQueryParameterException("unsupported notification preference field: " + key);
            }
            if (node == null || node.isNull()) {
                throw new InvalidNotificationQueryParameterException("notification preference field must not be null: " + key);
            }
            if (!node.isBoolean()) {
                throw new InvalidNotificationQueryParameterException(
                        "notification preference field must be boolean: " + key + " = " + node);
            }

            changes.put(toField(key), node.booleanValue());
        }

        return new NotificationPreferencePatchRequest(changes);
    }

    public NotificationPreferencePatchCommand toCommand() {
        return new NotificationPreferencePatchCommand(Map.copyOf(this.changes));
    }

    private static NotificationPreferenceField toField(final String key) {
        return switch (key) {
            case "raidStartEnabled" -> NotificationPreferenceField.RAID_START;
            case "raidCancelledEnabled" -> NotificationPreferenceField.RAID_CANCELLED;
            case "participationApprovedEnabled" -> NotificationPreferenceField.PARTICIPATION_APPROVED;
            case "pointsEarnedEnabled" -> NotificationPreferenceField.POINTS_EARNED;
            case "raidEndEnabled" -> NotificationPreferenceField.RAID_END;
            case "webPushEnabled" -> NotificationPreferenceField.WEB_PUSH;
            default -> throw new InvalidNotificationQueryParameterException(
                    "unsupported notification preference field: " + key);
        };
    }
}
