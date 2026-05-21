package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceView;

import java.time.OffsetDateTime;

public record NotificationPreferenceResponse(
        boolean raidStartEnabled,
        boolean raidCancelledEnabled,
        boolean participationApprovedEnabled,
        boolean pointsEarnedEnabled,
        boolean raidEndEnabled,
        boolean webPushEnabled,
        OffsetDateTime updatedAt
) {

    public static NotificationPreferenceResponse from(final NotificationPreferenceView view) {
        return new NotificationPreferenceResponse(
                view.raidStartEnabled(),
                view.raidCancelledEnabled(),
                view.participationApprovedEnabled(),
                view.pointsEarnedEnabled(),
                view.raidEndEnabled(),
                view.webPushEnabled(),
                view.updatedAt()
        );
    }
}
