package kr.echoturtle.auth.api;

import jakarta.servlet.http.HttpServletRequest;
import kr.echoturtle.auth.application.UserServiceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * auth-service 전용 예외 핸들러.
 *
 * <p>common-web {@code GlobalExceptionHandler}에서 처리되지 않는
 * auth-service 특화 예외를 RFC 9457 ProblemDetail로 변환한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@RestControllerAdvice
public class AuthExceptionHandler {

    /**
     * user-service 내부 API 호출 실패를 503 Service Unavailable로 변환한다.
     *
     * @param ex  UserServiceUnavailableException
     * @param req 요청 (instance URI 추출용)
     * @return 503 ProblemDetail
     */
    @ExceptionHandler(UserServiceUnavailableException.class)
    public ProblemDetail handleUserServiceUnavailable(
            final UserServiceUnavailableException ex,
            final HttpServletRequest req) {
        log.error("user-service 내부 API 호출 실패: uri={}, message={}", req.getRequestURI(), ex.getMessage());
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "내부 서비스 연결에 실패했습니다. 잠시 후 다시 시도해주세요."
        );
        problem.setTitle("Service Unavailable");
        problem.setInstance(java.net.URI.create(req.getRequestURI()));
        return problem;
    }
}
