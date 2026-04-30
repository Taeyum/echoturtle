package kr.echoturtle.monolithicapp.notification.application.dto;

import kr.echoturtle.monolithicapp.notification.domain.NotificationPreference;

import java.time.OffsetDateTime;

public record NotificationPreferenceView(
        boolean raidStartEnabled,
        boolean raidCancelledEnabled,
        boolean participationApprovedEnabled,
        boolean pointsEarnedEnabled,
        boolean raidEndEnabled,
        boolean webPushEnabled,
        OffsetDateTime updatedAt
) {

    public static NotificationPreferenceView from(final NotificationPreference preference) {
        return new NotificationPreferenceView(
                preference.isRaidStartEnabled(),
                preference.isRaidCancelledEnabled(),
                preference.isParticipationApprovedEnabled(),
                preference.isPointsEarnedEnabled(),
                preference.isRaidEndEnabled(),
                preference.isWebPushEnabled(),
                preference.getUpdatedAt()
        );
    }
}
