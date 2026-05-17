package kr.echoturtle.notification.domain;

/**
 * 알림 유형을 나타내는 열거형.
 *
 * <p>각 값은 {@link Notification#getType()} 필드 및
 * {@link NotificationPreference} 의 토글 필드와 대응된다.</p>
 *
 * @since 2026-05-17
 */
public enum NotificationType {

    /** 레이드(로봇 수거 작업) 관련 알림. */
    RAID,

    /** 수거 완료 알림. */
    PICKUP,

    /** 리포트/통계 알림. */
    REPORT,

    /** 시스템 공지 알림. */
    SYSTEM,

    /** 마케팅/이벤트 알림 (opt-in). */
    MARKETING
}
