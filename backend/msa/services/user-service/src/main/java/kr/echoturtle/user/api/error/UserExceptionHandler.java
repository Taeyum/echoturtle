package kr.echoturtle.user.api.error;

import jakarta.servlet.http.HttpServletRequest;
import kr.echoturtle.common.web.ProblemDetailFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * user-service 전용 예외 핸들러.
 *
 * <p>common-web 의 {@link kr.echoturtle.common.web.GlobalExceptionHandler} 가
 * {@link AccessDeniedException} 을 별도로 처리하지 않으므로, catch-all {@code Exception → 500}
 * 핸들러에 흡수되지 않도록 user-service 레벨에서 명시 핸들러를 둔다.</p>
 *
 * <p>{@link Ordered#HIGHEST_PRECEDENCE} 로 common-web 의 {@code GlobalExceptionHandler}
 * 보다 먼저 실행된다. 처리 대상은 다음과 같다:</p>
 *
 * <ul>
 *   <li>{@code @PreAuthorize} AOP 또는 {@code requestMatchers().hasRole(...)} 실패로 발생하는
 *       {@link AccessDeniedException} → 403 ProblemDetail
 *       ({@code SecurityConfig.accessDeniedHandler} 가 처리하지 못하고 controller AOP 단계에서
 *       throw 된 경우의 fallback)</li>
 * </ul>
 *
 * @since 2026-05-18
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UserExceptionHandler {

    private final ProblemDetailFactory problemDetailFactory;

    /**
     * {@link AccessDeniedException} 을 403 ProblemDetail 응답으로 변환한다.
     *
     * <p>인증된 사용자가 권한이 부족하여 접근이 거부된 경우 발생한다.
     * 미인증 요청은 {@code SecurityConfig.authenticationEntryPoint} 가 401 로 먼저 처리하므로
     * 여기까지 도달하지 않는다.</p>
     *
     * @param ex  접근 거부 예외
     * @param req 현재 HTTP 요청
     * @return 403 ProblemDetail 응답
     * @since 2026-05-18
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(
            final AccessDeniedException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.FORBIDDEN,
                "USER_403",
                "해당 리소스에 대한 접근 권한이 없습니다",
                req);
        log.warn("AccessDeniedException [{}] {}", req.getRequestURI(), ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }
}
