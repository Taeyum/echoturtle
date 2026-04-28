package kr.echoturtle.monolithicapp.notification.domain;

/**
 * 알림 유형을 정의한다.
 *
 * <p>새 유형 추가 시 {@link Notification#create} 의 dedupKey 자동 생성 로직도 함께 확장한다.</p>
 *
 * @since 2026-04-28
 */
public enum NotificationType {

    /** 레이드 시작 알림. */
    RAID_START,

    /** 레이드 종료 알림. */
    RAID_END,

    /** 포인트 적립 알림. */
    POINTS_EARNED
}
