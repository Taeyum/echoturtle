package kr.echoturtle.monolithicapp.notification.api.dto;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceView;

import java.time.OffsetDateTime;

/**
 * 알림 토글 설정 API 응답 DTO.
 *
 * @param raidStartEnabled    레이드 시작 알림 수신 여부
 * @param pointsEarnedEnabled 포인트 적립 알림 수신 여부
 * @param raidEndEnabled      레이드 종료 알림 수신 여부
 * @param webPushEnabled      OS 웹 푸시 사용 여부 (인앱 토글과 독립)
 * @param updatedAt           마지막 수정 시각 (UTC)
 * @since 2026-04-28
 */
public record NotificationPreferenceResponse(
        boolean raidStartEnabled,
        boolean pointsEarnedEnabled,
        boolean raidEndEnabled,
        boolean webPushEnabled,
        OffsetDateTime updatedAt
) {

    /**
     * {@link NotificationPreferenceView}로부터 API 응답 DTO를 생성한다.
     *
     * @param view 알림 토글 설정 조회 뷰
     * @return API 응답 DTO
     * @since 2026-04-28
     */
    public static NotificationPreferenceResponse from(final NotificationPreferenceView view) {
        return new NotificationPreferenceResponse(
                view.raidStartEnabled(),
                view.pointsEarnedEnabled(),
                view.raidEndEnabled(),
                view.webPushEnabled(),
                view.updatedAt()
        );
    }
}
