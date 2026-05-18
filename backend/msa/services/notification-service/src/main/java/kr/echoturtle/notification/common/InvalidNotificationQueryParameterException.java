package kr.echoturtle.notification.common;

import kr.echoturtle.common.web.BusinessException;

/**
 * 알림 조회 파라미터 또는 환경설정 patch 요청이 유효하지 않을 때 발생하는 예외.
 *
 * <p>지원하지 않는 preference 필드 키, null 값, non-boolean 값 등
 * 화이트리스트 검증 실패 시
 * {@link kr.echoturtle.notification.application.NotificationPreferenceService} 가 던진다.</p>
 *
 * <p>기본 ErrorCode 는 {@link NotificationErrorCode#NOTIF_009} (HTTP 400) 이다.</p>
 *
 * @since 2026-05-17
 */
public class InvalidNotificationQueryParameterException extends BusinessException {

    /**
     * 기본 에러 코드({@code NOTIF_009}) 로 예외를 생성한다.
     *
     * @since 2026-05-17
     */
    public InvalidNotificationQueryParameterException() {
        super(NotificationErrorCode.NOTIF_009);
    }

    /**
     * 지정한 에러 코드와 상세 메시지로 예외를 생성한다.
     *
     * @param errorCode     구체적인 실패 이유를 나타내는 에러 코드
     * @param detailMessage 로그에 남길 상세 메시지
     * @since 2026-05-17
     */
    public InvalidNotificationQueryParameterException(
            final NotificationErrorCode errorCode,
            final String detailMessage) {
        super(errorCode, detailMessage);
    }
}
