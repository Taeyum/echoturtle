package kr.echoturtle.notification.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import kr.echoturtle.common.web.ProblemDetailFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Spring Security 인가 거부 예외를 403 ProblemDetail로 변환한다.
 *
 * <p>Spring Security 6.x 는 {@code @PreAuthorize} 실패 시
 * {@link AuthorizationDeniedException} 을 던진다.
 * {@code common-web} 의 {@link kr.echoturtle.common.web.GlobalExceptionHandler} 는
 * {@code spring-security} 의존성이 없어 본 예외를 처리할 수 없으므로,
 * notification-service 전용 핸들러로 분리하여 403 응답을 보장한다.</p>
 *
 * <p>{@link Order} 값을 최소화하여 {@link GlobalExceptionHandler} 보다 먼저 평가된다.</p>
 *
 * @since 2026-05-18
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
@Order(0)
public class SecurityExceptionHandler {

    private final ProblemDetailFactory problemDetailFactory;

    /**
     * {@code @PreAuthorize} 권한 거부를 403 ProblemDetail로 변환한다.
     *
     * @param ex  권한 거부 예외
     * @param req 요청
     * @return 403 ProblemDetail 응답
     */
    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAuthorizationDenied(
            final AuthorizationDeniedException ex, final HttpServletRequest req) {
        final HttpStatus status = HttpStatus.FORBIDDEN;
        final String code = "COMMON_" + status.value();
        final ProblemDetail body = this.problemDetailFactory.of(status, code, status.getReasonPhrase(), req);
        log.warn("AuthorizationDeniedException: {}", ex.getMessage());
        return ResponseEntity.status(status).body(body);
    }
}
