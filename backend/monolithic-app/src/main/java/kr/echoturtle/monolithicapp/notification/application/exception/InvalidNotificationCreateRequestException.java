package kr.echoturtle.monolithicapp.notification.application.exception;

import kr.echoturtle.monolithicapp.common.error.BusinessException;

/**
 * 알림 생성 요청이 유효하지 않을 때 던지는 예외.
 *
 * @since 2026-05-07
 */
public class InvalidNotificationCreateRequestException extends BusinessException {

    /**
     * 기본 메시지로 예외를 생성한다.
     *
     * @since 2026-05-07
     */
    public InvalidNotificationCreateRequestException() {
        super(NotificationErrorCode.NOTIF_005);
    }

    /**
     * 상세 메시지로 예외를 생성한다.
     *
     * @param detail 상세 메시지
     * @since 2026-05-07
     */
    public InvalidNotificationCreateRequestException(final String detail) {
        super(NotificationErrorCode.NOTIF_005, detail);
    }
}
