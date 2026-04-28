package kr.echoturtle.monolithicapp.notification.application.service;

/**
 * 알림 목록 조회 필터 유형을 정의한다.
 *
 * @since 2026-04-28
 */
public enum NotificationFilter {

    /** 모든 알림을 조회한다. */
    ALL,

    /** 읽지 않은 알림만 조회한다. */
    UNREAD
}
