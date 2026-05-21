package kr.echoturtle.notification.common;

import kr.echoturtle.common.web.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * notification-service 도메인 에러 코드를 정의한다.
 *
 * <p>코드 prefix 는 {@code NOTIF_} 이며, 3자리 번호로 구성된다.
 * {@link kr.echoturtle.common.web.BusinessException} 과 함께 사용하여
 * {@link kr.echoturtle.common.web.GlobalExceptionHandler} 가 RFC 9457 ProblemDetail 로 변환한다.</p>
 *
 * @since 2026-05-17
 */
public enum NotificationErrorCode implements ErrorCode {

    /** Push 구독 저장 중 내부 오류가 발생한 경우. */
    NOTIF_001(HttpStatus.INTERNAL_SERVER_ERROR, "NOTIF_001", "Push 구독 저장 중 오류가 발생했습니다"),

    /** Push 구독을 찾을 수 없는 경우. */
    NOTIF_002(HttpStatus.NOT_FOUND, "NOTIF_002", "Push 구독을 찾을 수 없습니다"),

    /** Push 구독 소유자가 아닌 사용자가 조작을 시도하는 경우. */
    NOTIF_003(HttpStatus.FORBIDDEN, "NOTIF_003", "해당 Push 구독에 대한 권한이 없습니다"),

    /** 유효하지 않은 Push 구독 정보(endpoint, 키 포맷 등)가 전달된 경우. */
    NOTIF_004(HttpStatus.BAD_REQUEST, "NOTIF_004", "유효하지 않은 Push 구독 정보입니다"),

    /** endpoint 의 scheme 이 https 가 아닌 경우. */
    NOTIF_005(HttpStatus.BAD_REQUEST, "NOTIF_005", "Push endpoint 는 HTTPS 스킴이어야 합니다"),

    /** expirationTime 이 현재 시각보다 과거인 경우. */
    NOTIF_006(HttpStatus.BAD_REQUEST, "NOTIF_006", "Push 구독 만료 시각이 이미 지났습니다"),

    /** endpoint 호스트가 비어 있거나 파싱 불가한 경우. */
    NOTIF_007(HttpStatus.BAD_REQUEST, "NOTIF_007", "Push endpoint 의 호스트를 파싱할 수 없습니다"),

    /** 알림 생성 요청 정보(type, title, body 등)가 유효하지 않은 경우. */
    NOTIF_008(HttpStatus.BAD_REQUEST, "NOTIF_008", "유효하지 않은 알림 생성 요청입니다"),

    /** 알림 조회 파라미터 또는 환경설정 patch 필드가 유효하지 않은 경우. */
    NOTIF_009(HttpStatus.BAD_REQUEST, "NOTIF_009", "유효하지 않은 알림 파라미터입니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    NotificationErrorCode(final HttpStatus httpStatus, final String code, final String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    /**
     * HTTP 상태 코드를 반환한다.
     *
     * @return HTTP 상태
     */
    @Override
    public HttpStatus status() {
        return this.httpStatus;
    }

    /**
     * 도메인 에러 코드 문자열을 반환한다.
     *
     * @return NOTIF_NNN 형식의 코드
     */
    @Override
    public String code() {
        return this.code;
    }

    /**
     * 사용자에게 노출 가능한 한글 메시지를 반환한다.
     *
     * @return 한글 메시지
     */
    @Override
    public String message() {
        return this.message;
    }
}
