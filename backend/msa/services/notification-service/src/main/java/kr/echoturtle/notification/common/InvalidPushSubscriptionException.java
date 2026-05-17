package kr.echoturtle.notification.common;

import kr.echoturtle.common.web.BusinessException;

/**
 * Push 구독 정보가 유효하지 않을 때 발생하는 예외.
 *
 * <p>endpoint scheme 검증, host 파싱 실패, expirationTime 과거 시각 등
 * 도메인 의미론 검증 실패 시 {@link kr.echoturtle.notification.application.PushSubscriptionService} 가 던진다.</p>
 *
 * <p>기본 ErrorCode 는 {@link NotificationErrorCode#NOTIF_004} (HTTP 400) 이며,
 * 더 구체적인 코드가 필요한 경우 {@link #InvalidPushSubscriptionException(NotificationErrorCode)} 를 사용한다.</p>
 *
 * @since 2026-05-17
 */
public class InvalidPushSubscriptionException extends BusinessException {

    /**
     * 기본 에러 코드({@code NOTIF_004}) 로 예외를 생성한다.
     *
     * @since 2026-05-17
     */
    public InvalidPushSubscriptionException() {
        super(NotificationErrorCode.NOTIF_004);
    }

    /**
     * 지정한 notification 에러 코드로 예외를 생성한다.
     *
     * @param errorCode 구체적인 실패 이유를 나타내는 에러 코드
     * @since 2026-05-17
     */
    public InvalidPushSubscriptionException(final NotificationErrorCode errorCode) {
        super(errorCode);
    }

    /**
     * 지정한 에러 코드와 상세 메시지로 예외를 생성한다.
     *
     * @param errorCode     구체적인 실패 이유를 나타내는 에러 코드
     * @param detailMessage 로그에 남길 상세 메시지
     * @since 2026-05-17
     */
    public InvalidPushSubscriptionException(final NotificationErrorCode errorCode, final String detailMessage) {
        super(errorCode, detailMessage);
    }
}
