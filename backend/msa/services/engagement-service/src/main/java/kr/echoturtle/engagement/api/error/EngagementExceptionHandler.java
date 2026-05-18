package kr.echoturtle.engagement.api.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * Engagement 서비스 전역 예외 핸들러.
 *
 * <p>common-web 의 {@link kr.echoturtle.common.web.GlobalExceptionHandler} 를 상속하지 않고
 * {@link ProblemDetailFactory} 를 위임하여 engagement 도메인 전용 핸들러로 구성한다.
 * {@link Ordered#HIGHEST_PRECEDENCE} 로 GlobalExceptionHandler 보다 먼저 실행되어
 * engagement 전용 ErrorCode 를 우선 적용한다.</p>
 *
 * <ul>
 *   <li>{@link BusinessException} → ErrorCode 기반 ProblemDetail (4xx)</li>
 *   <li>{@link ConstraintViolationException} → 422 ProblemDetail (ENG_004) + violations 목록</li>
 *   <li>{@link MethodArgumentNotValidException} → 400 ProblemDetail + errors 배열</li>
 *   <li>그 외 {@link Exception} → 500 ProblemDetail (스택 로그 + 메시지 마스킹)</li>
 * </ul>
 *
 * <p>{@link AccessDeniedException} 은 {@link org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity}
 * AOP 로 발생하며, 인증 여부와 관계없이 모두 403 을 반환한다.</p>
 *
 * @since 2026-05-11
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EngagementExceptionHandler {

    private final ProblemDetailFactory problemDetailFactory;

    /**
     * {@link BusinessException} 을 ErrorCode 기반 ProblemDetail 로 변환한다.
     *
     * @param ex  도메인 예외
     * @param req 현재 HTTP 요청
     * @return ErrorCode 상태 코드 기반 ProblemDetail 응답
     * @since 2026-05-11
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ProblemDetail> handleBusiness(
            final BusinessException ex, final HttpServletRequest req) {
        final var ec = ex.getErrorCode();
        final ProblemDetail body = this.problemDetailFactory.of(ec, ex.getMessage(), req);
        log.warn("BusinessException [{}] {}", ec.code(), ex.getMessage());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * Bean Validation {@code @Min}/{@code @Max} 등 {@code @RequestParam} 검증 실패를 422 ProblemDetail 로 변환한다.
     *
     * <p>{@link org.springframework.validation.annotation.Validated} 가 부착된 Controller 에서
     * 메서드 파라미터 제약 위반 시 발생하며, ENG_004(INVALID_PARAMETER) 코드를 반환한다.</p>
     *
     * @param ex  제약 위반 예외
     * @param req 현재 HTTP 요청
     * @return 422 ProblemDetail 응답
     * @since 2026-05-11
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(
            final ConstraintViolationException ex, final HttpServletRequest req) {
        final EngagementErrorCode ec = EngagementErrorCode.INVALID_PARAMETER;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ex.getMessage(), req);
        log.warn("ConstraintViolationException [{}] {}", ec.code(), ex.getMessage());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * 필수 요청 파라미터 누락을 400 ProblemDetail({@code COMMON_003}) 로 변환한다.
     *
     * <p>{@code @RequestParam} 없이 요청이 들어올 때 Spring MVC 가 발생시키는 예외를 처리한다.
     * {@link Ordered#HIGHEST_PRECEDENCE} 로 인해 catch-all 보다 먼저 실행되어야 하므로
     * 이 핸들러를 명시적으로 등록한다.</p>
     *
     * @param ex  필수 파라미터 누락 예외
     * @param req 현재 HTTP 요청
     * @return 400 ProblemDetail 응답
     * @since 2026-05-14
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ProblemDetail> handleMissingParam(
            final MissingServletRequestParameterException ex, final HttpServletRequest req) {
        final String detail = String.format(
                "필수 요청 파라미터 '%s' (%s) 가 누락되었습니다", ex.getParameterName(), ex.getParameterType());
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.BAD_REQUEST, "COMMON_003", detail, req);
        log.warn("MissingServletRequestParameterException: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * 경로 변수 타입 변환 실패를 400 ProblemDetail 로 변환한다.
     *
     * <p>잘못된 UUID 형식 등 경로 변수 타입 미스매치를 처리한다.</p>
     *
     * @param ex  타입 변환 실패 예외
     * @param req 현재 HTTP 요청
     * @return 400 ProblemDetail 응답
     * @since 2026-05-11
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(
            final MethodArgumentTypeMismatchException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.BAD_REQUEST, "BAD_REQUEST", "요청 파라미터 형식이 올바르지 않습니다", req);
        log.warn("MethodArgumentTypeMismatchException: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Bean Validation 실패를 400 ProblemDetail + errors 배열로 변환한다.
     *
     * @param ex  검증 실패 예외
     * @param req 현재 HTTP 요청
     * @return 400 ProblemDetail 응답 (errors 필드에 필드 오류 목록 포함)
     * @since 2026-05-11
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(
            final MethodArgumentNotValidException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "요청 데이터 검증에 실패했습니다", req);
        final List<FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new FieldError(fe.getField(), fe.getDefaultMessage()))
                .toList();
        this.problemDetailFactory.withFieldErrors(body, errors);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Spring Security 접근 거부 예외를 403 ProblemDetail 로 변환한다.
     *
     * <p>{@link org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity}
     * AOP 로 발생하는 {@link AccessDeniedException} 을 처리한다.
     * 미인증 사용자와 권한 부족 사용자 모두 403 을 반환한다.</p>
     *
     * @param ex  접근 거부 예외
     * @param req 현재 HTTP 요청
     * @return 403 ProblemDetail 응답
     * @since 2026-05-11
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(
            final AccessDeniedException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.FORBIDDEN, "ENG_003", "해당 리소스에 대한 접근 권한이 없습니다", req);
        log.warn("AccessDeniedException: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    /**
     * {@link ResponseStatusException} 을 해당 HTTP 상태 코드의 ProblemDetail 로 변환한다.
     *
     * <p>컨트롤러에서 직접 발생시킨 파라미터 검증 오류 (예: page 음수) 를 올바른 상태 코드로 응답한다.
     * Spring 기본 {@link org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler}
     * 보다 본 핸들러가 {@link Ordered#HIGHEST_PRECEDENCE} 로 먼저 실행되므로 여기서 처리한다.</p>
     *
     * @param ex  상태 코드 지정 예외
     * @param req 현재 HTTP 요청
     * @return ex 의 HTTP 상태 코드를 그대로 사용하는 ProblemDetail 응답
     * @since 2026-05-18
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(
            final ResponseStatusException ex, final HttpServletRequest req) {
        final HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        final HttpStatus resolved = status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR;
        final ProblemDetail body = this.problemDetailFactory.of(
                resolved, "REQUEST_ERROR", ex.getReason() != null ? ex.getReason() : ex.getMessage(), req);
        log.warn("ResponseStatusException [{}] {}", resolved.value(), ex.getReason());
        return ResponseEntity.status(resolved).body(body);
    }

    /**
     * 매핑되지 않은 URL 호출을 404 ProblemDetail 로 변환한다.
     *
     * <p>본 advice 는 {@code @Order(HIGHEST_PRECEDENCE)} 로 등록되어
     * common-web {@code GlobalExceptionHandler} 의 같은 핸들러보다 먼저 매칭된다.
     * 명시 핸들러 없이는 {@link #handleUnknown} 의 catch-all 이 잡아 500 으로 응답하므로
     * 본 메서드로 회귀를 방지한다.</p>
     *
     * @param ex  미매핑 예외 (HTTP method + request URL 포함)
     * @param req 현재 HTTP 요청
     * @return 404 ProblemDetail 응답
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ProblemDetail> handleNoHandler(
            final NoHandlerFoundException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.NOT_FOUND, "NOT_FOUND", "요청한 리소스를 찾을 수 없습니다.", req);
        log.info("NoHandlerFoundException: {} {}", ex.getHttpMethod(), ex.getRequestURL());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * Spring 6.x 정적 리소스 fallback 단계에서 발생하는 {@link NoResourceFoundException} 을
     * 404 ProblemDetail 로 변환한다.
     *
     * <p>{@code spring.web.resources.add-mappings=false} 설정에도 {@link NoHandlerFoundException} 이 아닌
     * 본 예외가 던져지는 경로 (컨트롤러 미매핑 + 정적 핸들러도 매칭 실패) 를 명시 처리하여
     * {@link #handleUnknown} 의 500 변환에 흡수되지 않도록 한다.</p>
     *
     * @param ex  정적 리소스 미발견 예외
     * @param req 현재 HTTP 요청
     * @return 404 ProblemDetail 응답
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ProblemDetail> handleNoResource(
            final NoResourceFoundException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.NOT_FOUND, "NOT_FOUND", "요청한 리소스를 찾을 수 없습니다.", req);
        log.info("NoResourceFoundException: GET {}", req.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * 허용되지 않은 HTTP 메서드 호출을 405 ProblemDetail 로 변환한다.
     *
     * <p>endpoint 가 다른 method 로만 매핑되어 있을 때 발생 (예: GET 만 매핑된 path 에 POST 호출).
     * Spring 의 표준 예외이며 catch-all 의 500 변환에 흡수되지 않도록 명시 처리.</p>
     *
     * @param ex  메서드 미지원 예외
     * @param req 현재 HTTP 요청
     * @return 405 ProblemDetail 응답
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMethodNotSupported(
            final HttpRequestMethodNotSupportedException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "지원하지 않는 HTTP 메서드입니다.", req);
        log.info("HttpRequestMethodNotSupportedException: {} {}", ex.getMethod(), req.getRequestURI());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(body);
    }

    /**
     * 지원하지 않는 미디어 타입 요청을 415 ProblemDetail 로 변환한다.
     *
     * @param ex  미디어 타입 미지원 예외
     * @param req 현재 HTTP 요청
     * @return 415 ProblemDetail 응답
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMediaTypeNotSupported(
            final HttpMediaTypeNotSupportedException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "지원하지 않는 미디어 타입입니다.", req);
        log.info("HttpMediaTypeNotSupportedException: {} {}", ex.getContentType(), req.getRequestURI());
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(body);
    }

    /**
     * JSON 파싱 실패 등 요청 본문을 읽을 수 없는 경우를 400 ProblemDetail 로 변환한다.
     *
     * @param ex  메시지 읽기 실패 예외
     * @param req 현재 HTTP 요청
     * @return 400 ProblemDetail 응답
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleMessageNotReadable(
            final HttpMessageNotReadableException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.BAD_REQUEST, "BAD_REQUEST",
                "요청 본문 형식이 올바르지 않습니다.", req);
        log.info("HttpMessageNotReadableException: {}", ex.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * 처리되지 않은 예외를 500 ProblemDetail 로 변환한다 (사용자 메시지는 마스킹).
     *
     * @param ex  미처리 예외
     * @param req 현재 HTTP 요청
     * @return 500 ProblemDetail 응답
     * @since 2026-05-11
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnknown(
            final Exception ex, final HttpServletRequest req) {
        log.error("Unhandled exception in engagement-service", ex);
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "서버 내부 오류가 발생했습니다", req);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    /**
     * 필드 검증 오류를 담는 중첩 레코드.
     *
     * @param field   검증에 실패한 필드명
     * @param message 검증 실패 사유 메시지
     * @since 2026-05-11
     */
    public record FieldError(String field, String message) {}
}
