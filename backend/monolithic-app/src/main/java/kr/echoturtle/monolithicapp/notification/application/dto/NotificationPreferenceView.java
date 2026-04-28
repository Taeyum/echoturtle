package kr.echoturtle.monolithicapp.notification.application.dto;

import kr.echoturtle.monolithicapp.notification.domain.NotificationPreference;

import java.time.OffsetDateTime;

/**
 * 알림 토글 설정 조회 응답 DTO.
 *
 * @param raidStartEnabled    레이드 시작 알림 수신 여부
 * @param pointsEarnedEnabled 포인트 적립 알림 수신 여부
 * @param raidEndEnabled      레이드 종료 알림 수신 여부
 * @param webPushEnabled      웹 푸시 알림 수신 여부
 * @param updatedAt           마지막 수정 시각
 * @since 2026-04-28
 */
public record NotificationPreferenceView(
        boolean raidStartEnabled,
        boolean pointsEarnedEnabled,
        boolean raidEndEnabled,
        boolean webPushEnabled,
        OffsetDateTime updatedAt
) {

    /**
     * NotificationPreference 엔티티로부터 뷰 객체를 생성한다.
     *
     * @param preference 알림 토글 설정 엔티티
     * @return NotificationPreferenceView 인스턴스
     * @since 2026-04-28
     */
    public static NotificationPreferenceView from(final NotificationPreference preference) {
        return new NotificationPreferenceView(
                preference.isRaidStartEnabled(),
                preference.isPointsEarnedEnabled(),
                preference.isRaidEndEnabled(),
                preference.isWebPushEnabled(),
                preference.getUpdatedAt()
        );
    }
}
