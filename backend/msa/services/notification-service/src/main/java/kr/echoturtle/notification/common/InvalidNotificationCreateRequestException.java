package kr.echoturtle.notification.common;

import kr.echoturtle.common.web.BusinessException;

/**
 * 알림 생성 요청이 유효하지 않을 때 발생하는 예외.
 *
 * <p>type 존재 여부, title/body 길이 초과 등 도메인 의미론 검증 실패 시
 * {@link kr.echoturtle.notification.application.NotificationAdminService} 가 던진다.</p>
 *
 * <p>기본 ErrorCode 는 {@link NotificationErrorCode#NOTIF_008} (HTTP 400) 이다.</p>
 *
 * @since 2026-05-17
 */
public class InvalidNotificationCreateRequestException extends BusinessException {

    /**
     * 기본 에러 코드({@code NOTIF_008}) 로 예외를 생성한다.
     *
     * @since 2026-05-17
     */
    public InvalidNotificationCreateRequestException() {
        super(NotificationErrorCode.NOTIF_008);
    }

    /**
     * 지정한 에러 코드와 상세 메시지로 예외를 생성한다.
     *
     * @param errorCode     구체적인 실패 이유를 나타내는 에러 코드
     * @param detailMessage 로그에 남길 상세 메시지
     * @since 2026-05-17
     */
    public InvalidNotificationCreateRequestException(
            final NotificationErrorCode errorCode,
            final String detailMessage) {
        super(errorCode, detailMessage);
    }
}
