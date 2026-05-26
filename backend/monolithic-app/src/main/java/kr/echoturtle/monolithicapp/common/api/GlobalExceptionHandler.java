package kr.echoturtle.monolithicapp.common.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.error.CommonErrorCode;
import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import kr.echoturtle.monolithicapp.common.error.RetryAfterException;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 전역 예외를 RFC 9457 ProblemDetail로 변환한다.
 *
 * <ul>
 *   <li>{@link BusinessException} → ErrorCode 기반 ProblemDetail</li>
 *   <li>{@link MethodArgumentNotValidException} → 400 + {@link FieldError} 배열</li>
 *   <li>{@link ConstraintViolationException} → 400 + 제약 위반 메시지</li>
 *   <li>{@link HttpMessageNotReadableException} → 400 + JSON 파싱 실패 메시지</li>
 *   <li>{@link MissingServletRequestParameterException} → 400 + 누락된 파라미터명·타입 포함 detail</li>
 *   <li>{@link MethodArgumentTypeMismatchException} → 400 + 파라미터명·입력값 포함 detail</li>
 *   <li>{@link AuthenticationException} → 401 + loginContext (Filter 미처리 fallback)</li>
 *   <li>{@link AccessDeniedException} → 403 + loginContext (GuestPrincipal 여부로 코드 분기)</li>
 *   <li>{@link NoHandlerFoundException} → 404 (매핑되지 않은 URL)</li>
 *   <li>{@link NoResourceFoundException} → 404 (정적 리소스 fallback에서 미발견)</li>
 *   <li>{@link MaxUploadSizeExceededException} → 413 (multipart max-file-size 초과)</li>
 *   <li>그 외 {@link Exception} → 500 (스택 로그 + 사용자 메시지 마스킹)</li>
 * </ul>
 *
 * @since 2026-04-23
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private static final String REFRESH_PATH = "/api/v1/auth/token/refresh";

    private final ProblemDetailFactory problemDetailFactory;
    private final ExpireRefreshCookieProvider expireRefreshCookieProvider;

    /**
     * 필드 검증 오류를 담는 응답 객체.
     *
     * @param field   검증에 실패한 필드명
     * @param message 검증 실패 사유 메시지
     * @since 2026-04-26
     */
    public record FieldError(String field, String message) {}

    /**
     * BusinessException을 ErrorCode 기반 ProblemDetail로 변환한다.
     *
     * <p>{@link RetryAfterException}을 구현한 예외는 응답에 {@code Retry-After} 헤더를 추가한다.</p>
     *
     * <p>Refresh 엔드포인트({@value #REFRESH_PATH}) 에서 POST 방식으로 {@link AuthErrorCode#REFRESH_TOKEN_REUSE}
     * 가 발생한 경우, path / method / errorCode 3중 가드를 통과하면
     * {@link ExpireRefreshCookieProvider}를 통해 만료 쿠키를 응답에 부착한다.
     * 다른 경로의 {@link BusinessException} false-positive 방지를 위해 3중 가드가 모두 필요하다.</p>
     *
     * @param ex  변환 대상 예외
     * @param req 요청 (instance URI 추출용)
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ProblemDetail> handleBusiness(final BusinessException ex, final HttpServletRequest req) {
        final ErrorCode ec = ex.getErrorCode();
        final ProblemDetail body = this.problemDetailFactory.of(ec, ex.getMessage(), req);
        log.warn("BusinessException [{}] {}", ec.code(), ex.getMessage());
        if (ex instanceof RetryAfterException retryAfterEx) {
            final HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterEx.getRetryAfterSeconds()));
            return ResponseEntity.status(ec.status()).headers(headers).body(body);
        }
        final boolean isRefreshPath = REFRESH_PATH.equals(req.getRequestURI());
        final boolean isPost = "POST".equalsIgnoreCase(req.getMethod());
        final boolean isReuse = ec == AuthErrorCode.REFRESH_TOKEN_REUSE;
        if (isRefreshPath && isPost && isReuse) {
            final HttpHeaders cookieHeaders = new HttpHeaders();
            cookieHeaders.add(HttpHeaders.SET_COOKIE,
                    this.expireRefreshCookieProvider.buildExpireRefreshCookie().toString());
            return ResponseEntity.status(ec.status()).headers(cookieHeaders).body(body);
        }
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * Bean Validation 실패를 400 ProblemDetail + errors 배열로 변환한다.
     *
     * @param ex  검증 실패 예외
     * @param req 요청
     * @return ProblemDetail 응답 (errors 필드에 {@link FieldError} 목록 포함)
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(final MethodArgumentNotValidException ex, final HttpServletRequest req) {
        final ErrorCode ec = CommonErrorCode.VALIDATION_FAILED;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        final List<FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new FieldError(fe.getField(), fe.getDefaultMessage()))
                .toList();
        this.problemDetailFactory.withFieldErrors(body, errors);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * {@code @Validated} 파라미터 제약 위반을 400 ProblemDetail로 변환한다.
     *
     * @param ex  제약 위반 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraint(final ConstraintViolationException ex, final HttpServletRequest req) {
        final ErrorCode ec = CommonErrorCode.VALIDATION_FAILED;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ex.getMessage(), req);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * 요청 본문 JSON 파싱 실패를 400 ProblemDetail로 변환한다.
     *
     * @param ex  파싱 실패 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleMalformedJson(final HttpMessageNotReadableException ex, final HttpServletRequest req) {
        final ErrorCode ec = CommonErrorCode.MALFORMED_JSON;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        log.warn("HttpMessageNotReadableException: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * 필수 RequestParam 누락을 400 ProblemDetail로 변환한다.
     *
     * <p>{@code @RequestParam(required=true)} 으로 선언된 파라미터가 요청에 없으면
     * Spring 이 {@link MissingServletRequestParameterException} 를 던진다. 본 핸들러가 없으면
     * catch-all {@code Exception.class} 로 떨어져 500 으로 응답되므로 별도 정의한다.
     * detail 메시지에 파라미터명과 타입을 포함하여 client 가 누락된 항목을 즉시 인지할 수 있도록 한다.</p>
     *
     * @param ex  파라미터 누락 예외
     * @param req 요청
     * @return 400 ProblemDetail 응답
     * @since 2026-05-09
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ProblemDetail> handleMissingParam(
            final MissingServletRequestParameterException ex, final HttpServletRequest req) {
        final String paramName = ex.getParameterName();
        final String paramType = ex.getParameterType();
        final String detail = String.format(
                "필수 요청 파라미터 '%s' (%s) 가 누락되었습니다", paramName, paramType);
        final ErrorCode ec = CommonErrorCode.VALIDATION_FAILED;
        final ProblemDetail body = this.problemDetailFactory.of(ec, detail, req);
        body.setProperty("parameter", paramName);
        body.setProperty("requiredType", paramType);
        log.warn("MissingServletRequestParameterException [param={}] type={}", paramName, paramType);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * PathVariable·RequestParam 타입 변환 실패를 400 ProblemDetail로 변환한다.
     *
     * <p>UUID 형식이 아닌 문자열이 UUID PathVariable로 전달되는 등의 타입 불일치 상황을
     * catch-all 500 으로 마스킹하지 않고 클라이언트가 즉시 인지할 수 있는 400으로 응답한다.
     * detail 메시지에 파라미터명과 입력값을 포함하여 디버깅을 돕는다.</p>
     *
     * @param ex  타입 변환 실패 예외
     * @param req 요청
     * @return 400 ProblemDetail 응답
     * @since 2026-05-07
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(
            final MethodArgumentTypeMismatchException ex, final HttpServletRequest req) {
        final String paramName = ex.getName();
        final Object paramValue = ex.getValue();
        final String detail = String.format(
                "요청 파라미터 '%s' 의 형식이 잘못되었습니다: '%s'", paramName, paramValue);
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.BAD_REQUEST, "COMMON_004", detail, req);
        body.setProperty("parameter", paramName);
        body.setProperty("requiredType",
                ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : null);
        log.warn("MethodArgumentTypeMismatchException [param={}] value={}", paramName, paramValue);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /**
     * Spring Security 인증 실패를 401 ProblemDetail로 변환한다 (Filter 미처리 fallback).
     *
     * <p>요청 URI 기반으로 {@link LoginContext}를 추론하여 extension field로 포함한다.</p>
     *
     * @param ex  인증 예외
     * @param req 요청
     * @return ProblemDetail 응답 (loginContext 포함)
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuth(final AuthenticationException ex, final HttpServletRequest req) {
        final ErrorCode ec = AuthErrorCode.TOKEN_INVALID;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        this.problemDetailFactory.withLoginContext(body, LoginContext.fromRequestUri(req.getRequestURI()).name());
        log.warn("AuthenticationException [{}] {}", ec.code(), ex.getMessage());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * Spring Security 권한 부족을 403 ProblemDetail로 변환한다 (Filter 미처리 fallback).
     *
     * <p>SecurityContext의 principal이 {@link GuestPrincipal}이면 게스트 전용 코드를 사용하고,
     * 그 외에는 {@link CommonErrorCode#FORBIDDEN}을 사용한다.
     * 요청 URI 기반으로 {@link LoginContext}를 추론하여 extension field로 포함한다.</p>
     *
     * @param ex  권한 부족 예외
     * @param req 요청
     * @return ProblemDetail 응답 (loginContext 포함)
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(final AccessDeniedException ex, final HttpServletRequest req) {
        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        final ErrorCode ec = (auth != null && auth.getPrincipal() instanceof GuestPrincipal)
                ? AuthErrorCode.GUEST_FORBIDDEN
                : CommonErrorCode.FORBIDDEN;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        this.problemDetailFactory.withLoginContext(body, LoginContext.fromRequestUri(req.getRequestURI()).name());
        log.warn("AccessDeniedException [{}] {}", ec.code(), ex.getMessage());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * 컨트롤러에서 명시적으로 throw한 {@link ResponseStatusException}을 그 status 그대로 ProblemDetail로 변환한다.
     *
     * <p>{@link #handleUnknown(Exception, HttpServletRequest)}의 catch-all 500 변환에 흡수되지 않도록
     * 보다 구체적인 핸들러로 분리한다.</p>
     *
     * @param ex  ResponseStatusException
     * @param req 요청
     * @return ProblemDetail 응답 (status는 {@link ResponseStatusException#getStatusCode()})
     * @since 2026-04-26
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatus(final ResponseStatusException ex, final HttpServletRequest req) {
        final HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        final String code = "COMMON_" + status.value();
        final String detail = ex.getReason() != null ? ex.getReason() : status.getReasonPhrase();
        final ProblemDetail body = this.problemDetailFactory.of(status, code, detail, req);
        log.warn("ResponseStatusException [{}] {}", status.value(), detail);
        return ResponseEntity.status(status).body(body);
    }

    /**
     * 매핑되지 않은 URL 요청을 404 ProblemDetail로 변환한다.
     *
     * <p>{@code spring.mvc.throw-exception-if-no-handler-found=true} 및
     * {@code spring.web.resources.add-mappings=false} 설정과 함께 동작한다.</p>
     *
     * @param ex  매핑 없음 예외
     * @param req 요청
     * @return ProblemDetail 응답
     * @since 2026-04-26
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ProblemDetail> handleNoHandler(
            final NoHandlerFoundException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.NOT_FOUND, "COMMON_404",
                "요청한 리소스를 찾을 수 없습니다.", req);
        log.info("NoHandlerFoundException: {} {}", ex.getHttpMethod(), ex.getRequestURL());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * Spring 6.x 의 정적 리소스 fallback 단계에서 발생하는 {@link NoResourceFoundException} 을 404 ProblemDetail 로 변환한다.
     *
     * <p>{@code add-mappings=false} 설정에도 {@link NoHandlerFoundException} 이 아닌 본 예외가 던져지는 경로
     * (예: 컨트롤러 미매핑 + 정적 핸들러도 매칭 실패)를 명시적으로 처리하여
     * catch-all {@link #handleUnknown(Exception, HttpServletRequest)} 의 500 변환에 흡수되지 않도록 한다.</p>
     *
     * @param ex  정적 리소스 미발견 예외
     * @param req 요청
     * @return 404 ProblemDetail 응답
     * @since 2026-04-27
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ProblemDetail> handleNoResource(
            final NoResourceFoundException ex, final HttpServletRequest req) {
        final ProblemDetail body = this.problemDetailFactory.of(
                HttpStatus.NOT_FOUND, "COMMON_404",
                "요청한 리소스를 찾을 수 없습니다.", req);
        log.info("NoResourceFoundException: GET {}", req.getRequestURI());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    /**
     * 지원하지 않는 Content-Type 요청을 415 ProblemDetail로 변환한다.
     *
     * <p>클라이언트가 {@code application/json} 이 아닌 Content-Type으로 요청하면
     * Spring MVC가 {@link HttpMediaTypeNotSupportedException}을 던진다.
     * 핸들러가 없으면 catch-all 500으로 마스킹되므로 명시 핸들러로 415를 반환한다.</p>
     *
     * @param ex  미지원 미디어 타입 예외
     * @param req 요청
     * @return 415 ProblemDetail 응답
     * @since 2026-05
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleUnsupportedMediaType(
            final HttpMediaTypeNotSupportedException ex, final HttpServletRequest req) {
        final ErrorCode ec = CommonErrorCode.UNSUPPORTED_MEDIA_TYPE;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        log.warn("HttpMediaTypeNotSupportedException: {} {}", ex.getContentType(), req.getRequestURI());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * 허용되지 않은 HTTP 메서드 호출을 405 ProblemDetail로 변환한다.
     *
     * <p>Spring MVC 기본 동작은 단순 status 응답이므로 명시 핸들러로 envelope 통일성을 보장한다.</p>
     *
     * @param ex  메서드 미지원 예외
     * @param req 요청
     * @return ProblemDetail 응답
     * @since 2026-04-26
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMethodNotAllowed(
            final HttpRequestMethodNotSupportedException ex, final HttpServletRequest req) {
        final ErrorCode ec = CommonErrorCode.METHOD_NOT_ALLOWED;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        log.warn("HttpRequestMethodNotSupportedException: {} {}", ex.getMethod(), req.getRequestURI());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * multipart 업로드 본문이 {@code spring.servlet.multipart.max-file-size} 또는
     * {@code max-request-size} 한도를 초과한 경우를 413 ProblemDetail 로 변환한다.
     *
     * <p>본 핸들러가 없으면 Spring 이 던지는 {@link MaxUploadSizeExceededException}
     * 이 catch-all {@code Exception.class} 로 떨어져 500 으로 마스킹된다.
     * 클라이언트(특히 IoT 디바이스)가 파일 크기 회귀를 즉시 인지하도록 413 으로 응답한다.</p>
     *
     * <p>iot 도메인 전용 코드({@code IOT_MEDIA_FILE_TOO_LARGE})를 직접 참조하면 common 패키지에
     * iot 패키지로의 역방향 의존이 생기므로, 도메인 무관 공통 코드
     * {@link CommonErrorCode#PAYLOAD_TOO_LARGE} 를 사용한다.</p>
     *
     * @param ex  업로드 크기 초과 예외
     * @param req 요청
     * @return 413 ProblemDetail 응답
     * @since 2026-05-26
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> handleMaxUploadSize(
            final MaxUploadSizeExceededException ex, final HttpServletRequest req) {
        final ErrorCode ec = CommonErrorCode.PAYLOAD_TOO_LARGE;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        log.warn("MaxUploadSizeExceededException: maxUploadSize={}B uri={}",
                ex.getMaxUploadSize(), req.getRequestURI());
        return ResponseEntity.status(ec.status()).body(body);
    }

    /**
     * 처리되지 않은 예외를 500 ProblemDetail로 변환한다 (사용자 메시지는 마스킹).
     *
     * @param ex  미처리 예외
     * @param req 요청
     * @return ProblemDetail 응답
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnknown(final Exception ex, final HttpServletRequest req) {
        log.error("Unhandled exception", ex);
        final ErrorCode ec = CommonErrorCode.INTERNAL_SERVER_ERROR;
        final ProblemDetail body = this.problemDetailFactory.of(ec, ec.message(), req);
        return ResponseEntity.status(ec.status()).body(body);
    }
}
