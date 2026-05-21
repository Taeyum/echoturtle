package kr.echoturtle.common.web;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * RFC 9457 ProblemDetail 응답 본문을 일관되게 생성하는 팩토리.
 *
 * <p>모든 ExceptionHandler와 SecurityFilter가 본 팩토리를 통해 ProblemDetail 본문을 생성하여
 * 응답 envelope을 통일한다. code, type URI, instance, timestamp(Clock 기반), traceId(MDC),
 * loginContext, errors[] 6축 필드를 일관 생성한다.</p>
 *
 * <p>instance URI 중 {@code /internal/}, {@code /admin/}, {@code /actuator/} 접두사는
 * 핑거프린팅 방지를 위해 redact 처리한다.</p>
 *
 * @since 2026-04-26
 */
@RequiredArgsConstructor
public class ProblemDetailFactory {

    private static final String TYPE_BASE = "https://errors.echoturtle.kr/";
    private static final String MDC_CORRELATION_ID_KEY = "correlationId";

    private final Clock clock;

    /**
     * ErrorCode 기반 ProblemDetail을 생성한다.
     *
     * @param ec     도메인 ErrorCode
     * @param detail 사용자 노출 메시지
     * @param req    현재 HTTP 요청
     * @return 생성된 ProblemDetail
     */
    public ProblemDetail of(final ErrorCode ec, final String detail, final HttpServletRequest req) {
        return this.of(ec.status(), ec.code(), detail, req);
    }

    /**
     * HTTP 상태, 코드, 메시지로 ProblemDetail을 생성한다.
     *
     * @param status HTTP 상태 코드
     * @param code   도메인 에러 코드 문자열
     * @param detail 사용자 노출 메시지
     * @param req    현재 HTTP 요청
     * @return 생성된 ProblemDetail
     */
    public ProblemDetail of(final HttpStatus status, final String code,
                            final String detail, final HttpServletRequest req) {
        final ProblemDetail pd = ProblemDetail.forStatus(status);
        pd.setType(URI.create(TYPE_BASE + code));
        pd.setTitle(status.getReasonPhrase());
        pd.setDetail(detail);
        pd.setInstance(URI.create(this.redactSensitive(req.getRequestURI())));
        pd.setProperty("code", code);
        pd.setProperty("timestamp", OffsetDateTime.now(this.clock).toString());
        this.correlationId().ifPresent(id -> pd.setProperty("traceId", id));
        return pd;
    }

    /**
     * ProblemDetail에 loginContext 확장 필드를 추가한다.
     *
     * @param pd           대상 ProblemDetail
     * @param loginContext 로그인 컨텍스트 값
     */
    public void withLoginContext(final ProblemDetail pd, final String loginContext) {
        pd.setProperty("loginContext", loginContext);
    }

    /**
     * ProblemDetail에 errors 배열 확장 필드를 추가한다.
     *
     * @param pd     대상 ProblemDetail
     * @param errors 필드 오류 목록
     */
    public void withFieldErrors(final ProblemDetail pd, final List<?> errors) {
        pd.setProperty("errors", errors);
    }

    private Optional<String> correlationId() {
        return Optional.ofNullable(MDC.get(MDC_CORRELATION_ID_KEY));
    }

    /**
     * 민감 경로 prefix를 가진 instance URI를 redact 처리한다.
     *
     * <p>RFC 3986 path 에서 {@code [} {@code ]} 는 illegal 이므로 {@link URI#create(String)} 가
     * 던지는 URISyntaxException 을 회피하기 위해 토큰을 path-segment-safe 한 문자열로 표기한다.</p>
     *
     * @param uri 원본 요청 URI
     * @return redact 처리된 URI 문자열
     */
    private String redactSensitive(final String uri) {
        if (uri == null) {
            return "";
        }
        if (uri.startsWith("/internal/")) {
            return "/internal/redacted";
        }
        if (uri.startsWith("/admin/")) {
            return "/admin/redacted";
        }
        if (uri.startsWith("/actuator/")) {
            return "/actuator/redacted";
        }
        return uri;
    }
}
