package kr.echoturtle.monolithicapp.notification.application.exception;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 알림 도메인 에러 코드 정의.
 *
 * <p>코드 체계: NOTIF_001 ~ NOTIF_099</p>
 *
 * @since 2026-04-28
 */
public enum NotificationErrorCode implements ErrorCode {

    /** 인증되지 않은 접근. */
    NOTIF_001(HttpStatus.UNAUTHORIZED, "NOTIF_001", "인증이 필요합니다"),

    /** 잘못된 조회 파라미터. */
    NOTIF_002(HttpStatus.BAD_REQUEST, "NOTIF_002", "잘못된 알림 조회 파라미터입니다"),

    /** 알림을 찾을 수 없음. */
    NOTIF_003(HttpStatus.NOT_FOUND, "NOTIF_003", "알림을 찾을 수 없습니다"),

    /** 푸시 구독 요청 검증 실패. */
    NOTIF_004(HttpStatus.BAD_REQUEST, "NOTIF_004", "푸시 구독 요청이 유효하지 않습니다"),

    /** 알림 생성 요청 검증 실패. */
    NOTIF_005(HttpStatus.BAD_REQUEST, "NOTIF_005", "알림 생성 요청이 유효하지 않습니다"),

    /** 요청 한도 초과. */
    NOTIF_007(HttpStatus.TOO_MANY_REQUESTS, "NOTIF_007", "요청 한도를 초과했습니다");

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
