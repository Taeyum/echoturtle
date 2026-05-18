package kr.echoturtle.notification.api;

import kr.echoturtle.notification.application.NotificationPreferenceView;

import java.time.OffsetDateTime;

/**
 * 알림 수신 환경설정 응답 DTO.
 *
 * <p>6개 boolean 토글과 최종 변경 시각을 포함한다.</p>
 *
 * @param raidNotificationEnabled   레이드 알림 수신 여부
 * @param pickupNotificationEnabled 수거 완료 알림 수신 여부
 * @param reportNotificationEnabled 리포트 알림 수신 여부
 * @param systemNotificationEnabled 시스템 알림 수신 여부
 * @param marketingEnabled          마케팅 알림 수신 여부
 * @param pushNotificationEnabled   Web Push 전체 on/off
 * @param updatedAt                 최종 변경 시각
 * @since 2026-05-17
 */
public record NotificationPreferenceResponse(
        boolean raidNotificationEnabled,
        boolean pickupNotificationEnabled,
        boolean reportNotificationEnabled,
        boolean systemNotificationEnabled,
        boolean marketingEnabled,
        boolean pushNotificationEnabled,
        OffsetDateTime updatedAt
) {

    /**
     * {@link NotificationPreferenceView} 로부터 응답 DTO 를 생성한다.
     *
     * @param view 서비스 레이어가 반환한 뷰 객체
     * @return 응답 DTO
     * @since 2026-05-17
     */
    public static NotificationPreferenceResponse from(final NotificationPreferenceView view) {
        return new NotificationPreferenceResponse(
                view.raidNotificationEnabled(),
                view.pickupNotificationEnabled(),
                view.reportNotificationEnabled(),
                view.systemNotificationEnabled(),
                view.marketingEnabled(),
                view.pushNotificationEnabled(),
                view.updatedAt()
        );
    }
}
