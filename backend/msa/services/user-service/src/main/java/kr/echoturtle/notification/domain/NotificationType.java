package kr.echoturtle.notification.domain;

/**
 * 알림 유형을 나타내는 열거형.
 *
 * @since 2026-05-10
 */
public enum NotificationType {

    /** 레이드 완료 알림. */
    RAID_COMPLETED,

    /** 레이드 취소 알림. */
    RAID_CANCELLED,

    /** 사진 확인 완료 알림. */
    PHOTO_CONFIRMED,

    /** 시스템 알림. */
    SYSTEM
}
