package kr.echoturtle.auth.infrastructure.user;

/**
 * user-service 내부 API 호출 실패를 나타내는 unchecked 예외.
 *
 * <p>5xx 응답, 타임아웃, 응답 body 파싱 실패 시 발생한다.</p>
 *
 * @since 2026-05-10
 */
public class UserServiceUnavailableException extends RuntimeException {

    /**
     * 메시지만으로 예외를 생성한다.
     *
     * @param message 예외 메시지
     */
    public UserServiceUnavailableException(final String message) {
        super(message);
    }

    /**
     * 메시지와 원인 예외로 예외를 생성한다.
     *
     * @param message 예외 메시지
     * @param cause   원인 예외
     */
    public UserServiceUnavailableException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
