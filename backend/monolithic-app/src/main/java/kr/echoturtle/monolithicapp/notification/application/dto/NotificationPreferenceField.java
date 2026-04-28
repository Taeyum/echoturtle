package kr.echoturtle.monolithicapp.notification.application.dto;

/**
 * 알림 토글 설정 필드 유형을 정의한다.
 *
 * @since 2026-04-28
 */
public enum NotificationPreferenceField {

    /** 레이드 시작 알림 수신 여부. */
    RAID_START,

    /** 포인트 적립 알림 수신 여부. */
    POINTS_EARNED,

    /** 레이드 종료 알림 수신 여부. */
    RAID_END,

    /** 웹 푸시 알림 수신 여부. */
    WEB_PUSH
}
