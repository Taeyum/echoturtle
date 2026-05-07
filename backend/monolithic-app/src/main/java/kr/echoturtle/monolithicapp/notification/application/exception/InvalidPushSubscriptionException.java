package kr.echoturtle.monolithicapp.notification.application.exception;

import kr.echoturtle.monolithicapp.common.error.BusinessException;

/**
 * 푸시 구독 요청의 service 단계 검증 실패를 나타낸다.
 *
 * <p>DTO {@code @Pattern} 1차 차단 이후, service 의 URI parse / scheme / host / expirationTime
 * 검증에서 발견된 사용자 입력 오류를 표현한다.
 * {@link NotificationErrorCode#NOTIF_004} 에 매핑되어 400 Bad Request + ProblemDetail 로 응답된다.</p>
 *
 * @since 2026-05-07
 */
public class InvalidPushSubscriptionException extends BusinessException {

    /**
     * 기본 메시지로 예외를 생성한다.
     *
     * @since 2026-05-07
     */
    public InvalidPushSubscriptionException() {
        super(NotificationErrorCode.NOTIF_004);
    }

    /**
     * 상세 메시지와 함께 예외를 생성한다.
     *
     * @param detail 사용자에게 표시 가능한 한국어/영문 사유
     * @since 2026-05-07
     */
    public InvalidPushSubscriptionException(final String detail) {
        super(NotificationErrorCode.NOTIF_004, detail);
    }
}
