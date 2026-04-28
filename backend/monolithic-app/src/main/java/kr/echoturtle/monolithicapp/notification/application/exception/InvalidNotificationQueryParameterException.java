package kr.echoturtle.monolithicapp.notification.application.exception;

import kr.echoturtle.monolithicapp.common.error.BusinessException;

/**
 * 알림 조회 파라미터가 유효하지 않을 때 던지는 예외.
 *
 * <p>{@link NotificationErrorCode#NOTIF_002}에 매핑되어 400 Bad Request로 응답된다.</p>
 *
 * @since 2026-04-28
 */
public class InvalidNotificationQueryParameterException extends BusinessException {

    /**
     * 기본 메시지로 예외를 생성한다.
     *
     * @since 2026-04-28
     */
    public InvalidNotificationQueryParameterException() {
        super(NotificationErrorCode.NOTIF_002);
    }

    /**
     * 상세 메시지와 함께 예외를 생성한다.
     *
     * @param detail 상세 사유 메시지
     * @since 2026-04-28
     */
    public InvalidNotificationQueryParameterException(final String detail) {
        super(NotificationErrorCode.NOTIF_002, detail);
    }

    /**
     * 원인 예외와 함께 예외를 생성한다.
     *
     * @param cause 원인 예외
     * @since 2026-04-28
     */
    public InvalidNotificationQueryParameterException(final Throwable cause) {
        super(NotificationErrorCode.NOTIF_002, cause);
    }
}
