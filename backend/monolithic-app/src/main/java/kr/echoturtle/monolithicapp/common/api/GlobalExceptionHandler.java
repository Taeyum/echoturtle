package kr.echoturtle.monolithicapp.common.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.List;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 전역 예외 → RFC 9457 ProblemDetail 변환.
 *
 * <ul>
 *   <li>{@link BusinessException} → ErrorCode 기반 ProblemDetail</li>
 *   <li>{@link MethodArgumentNotValidException} → 400 + 필드 오류 배열</li>
 *   <li>{@link ConstraintViolationException} → 400 + 제약 위반 메시지</li>
 *   <li>{@link AuthenticationException} / {@link AccessDeniedException} → 401 / 403 (Filter 미처리 fallback)</li>
 *   <li>그 외 {@link Exception} → 500 (스택 로그 + 사용자 메시지 마스킹)</li>
 * </ul>
 *
 * @since 2026-04-23
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * BusinessException을 ErrorCode 기반 ProblemDetail로 변환한다.
     *
     * @param ex 변환 대상 예외
     * @param req 요청 (instance URI 추출용)
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ProblemDetail> handleBusiness(final BusinessException ex, final HttpServletRequest req) {
        final ErrorCode ec = ex.getErrorCode();
        final ProblemDetail body = this.toProblem(ec.status(), ec.code(), ex.getMessage(), req);
        log.warn("BusinessException [{}] {}", ec.code(), ex.getMessage());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * Bean Validation 실패를 400 ProblemDetail + errors 배열로 변환한다.
     *
     * @param ex 검증 실패 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(final MethodArgumentNotValidException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.toProblem(HttpStatus.BAD_REQUEST, "COMMON_400", "요청 검증 실패", req);
        final List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .toList();
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    /**
     * {@code @Validated} 파라미터 제약 위반을 400 ProblemDetail로 변환한다.
     *
     * @param ex 제약 위반 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraint(final ConstraintViolationException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.toProblem(HttpStatus.BAD_REQUEST, "COMMON_400", ex.getMessage(), req);
        return ResponseEntity.badRequest().body(body);
    }

    /**
     * Spring Security 인증 실패를 401 ProblemDetail로 변환한다 (Filter 미처리 fallback).
     *
     * @param ex 인증 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuth(final AuthenticationException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.toProblem(HttpStatus.UNAUTHORIZED, "AUTH_401", ex.getMessage(), req);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    /**
     * Spring Security 권한 부족을 403 ProblemDetail로 변환한다 (Filter 미처리 fallback).
     *
     * @param ex 권한 부족 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(final AccessDeniedException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.toProblem(HttpStatus.FORBIDDEN, "AUTH_403", ex.getMessage(), req);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    /**
     * 처리되지 않은 예외를 500 ProblemDetail로 변환한다 (사용자 메시지는 마스킹).
     *
     * @param ex 미처리 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnknown(final Exception ex, final HttpServletRequest req) {
        log.error("Unhandled exception", ex);
        final ProblemDetail body = this.toProblem(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_500", "서버 오류가 발생했습니다.", req);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    private ProblemDetail toProblem(final HttpStatus status, final String code, final String detail, final HttpServletRequest req) {
        final ProblemDetail pd = ProblemDetail.forStatus(status);
        pd.setType(URI.create("https://echoturtle.kr/errors/" + code));
        pd.setTitle(status.getReasonPhrase());
        pd.setDetail(detail);
        pd.setInstance(URI.create(req.getRequestURI()));
        pd.setProperty("code", code);
        return pd;
    }
}
