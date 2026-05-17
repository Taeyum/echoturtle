package kr.echoturtle.notification.application;

import kr.echoturtle.notification.domain.NotificationPreference.PatchCommand;

/**
 * 알림 환경설정 PATCH 애플리케이션 커맨드.
 *
 * <p>API 레이어에서 필드 화이트리스트 검증 후 생성된다.
 * null 은 "변경 없음"을 의미하며, 변경할 필드만 non-null 로 설정된다.</p>
 *
 * @param raidNotificationEnabled   레이드 알림; null 이면 유지
 * @param pickupNotificationEnabled 수거 완료 알림; null 이면 유지
 * @param reportNotificationEnabled 리포트 알림; null 이면 유지
 * @param systemNotificationEnabled 시스템 알림; null 이면 유지
 * @param marketingEnabled          마케팅 알림; null 이면 유지
 * @param pushNotificationEnabled   Push 전체 on/off; null 이면 유지
 * @since 2026-05-17
 */
public record NotificationPreferencePatchCommand(
        Boolean raidNotificationEnabled,
        Boolean pickupNotificationEnabled,
        Boolean reportNotificationEnabled,
        Boolean systemNotificationEnabled,
        Boolean marketingEnabled,
        Boolean pushNotificationEnabled
) {

    /**
     * 이 커맨드를 도메인 {@link PatchCommand} 로 변환한다.
     *
     * @return 도메인 레이어용 PatchCommand
     * @since 2026-05-17
     */
    public PatchCommand toDomainCommand() {
        return new PatchCommand(
                this.raidNotificationEnabled,
                this.pickupNotificationEnabled,
                this.reportNotificationEnabled,
                this.systemNotificationEnabled,
                this.marketingEnabled,
                this.pushNotificationEnabled
        );
    }
}
