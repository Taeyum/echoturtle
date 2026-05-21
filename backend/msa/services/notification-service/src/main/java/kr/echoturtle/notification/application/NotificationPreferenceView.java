package kr.echoturtle.notification.application;

import kr.echoturtle.notification.domain.NotificationPreference;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 환경설정 서비스 응답 뷰.
 *
 * <p>서비스 레이어가 API 레이어로 반환하는 불변 뷰 객체다.
 * {@link NotificationPreference.Snapshot} 으로부터 생성된다.</p>
 *
 * @param id                        환경설정 ID
 * @param userId                    사용자 ID
 * @param raidNotificationEnabled   레이드 알림 수신 여부
 * @param pickupNotificationEnabled 수거 완료 알림 수신 여부
 * @param reportNotificationEnabled 리포트 알림 수신 여부
 * @param systemNotificationEnabled 시스템 알림 수신 여부
 * @param marketingEnabled          마케팅 알림 수신 여부
 * @param pushNotificationEnabled   Web Push 전체 on/off
 * @param updatedAt                 최종 변경 시각
 * @since 2026-05-17
 */
public record NotificationPreferenceView(
        UUID id,
        UUID userId,
        boolean raidNotificationEnabled,
        boolean pickupNotificationEnabled,
        boolean reportNotificationEnabled,
        boolean systemNotificationEnabled,
        boolean marketingEnabled,
        boolean pushNotificationEnabled,
        OffsetDateTime updatedAt
) {

    /**
     * {@link NotificationPreference.Snapshot} 으로부터 뷰를 생성한다.
     *
     * @param snapshot 엔티티 스냅샷
     * @return 생성된 뷰
     * @since 2026-05-17
     */
    public static NotificationPreferenceView from(final NotificationPreference.Snapshot snapshot) {
        return new NotificationPreferenceView(
                snapshot.id(),
                snapshot.userId(),
                snapshot.raidNotificationEnabled(),
                snapshot.pickupNotificationEnabled(),
                snapshot.reportNotificationEnabled(),
                snapshot.systemNotificationEnabled(),
                snapshot.marketingEnabled(),
                snapshot.pushNotificationEnabled(),
                snapshot.updatedAt()
        );
    }
}
