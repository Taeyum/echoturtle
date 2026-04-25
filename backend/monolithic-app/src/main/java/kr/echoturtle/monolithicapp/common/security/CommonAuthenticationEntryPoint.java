package kr.echoturtle.monolithicapp.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.echoturtle.monolithicapp.common.api.LoginContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.time.OffsetDateTime;

/**
 * 인증 실패 시 RFC 9457 ProblemDetail 형식으로 401 응답을 작성한다.
 *
 * <p>설계 근거: docs/03_security.md §6</p>
 *
 * @since 2026-04-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommonAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String DEFAULT_AUTH_ERROR_CODE = "AUTH_010";
    private static final String ERROR_TYPE_BASE = "https://errors.echoturtle.kr/";

    private final ObjectMapper objectMapper;

    /**
     * 401 응답을 생성한다.
     *
     * @param request  요청
     * @param response 응답
     * @param ex       인증 예외
     * @throws IOException I/O 예외
     */
    @Override
    public void commence(final HttpServletRequest request,
                         final HttpServletResponse response,
                         final AuthenticationException ex) throws IOException {
        log.debug("인증 실패: path={}, message={}", request.getRequestURI(), ex.getMessage());

        final ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        problem.setType(URI.create(ERROR_TYPE_BASE + DEFAULT_AUTH_ERROR_CODE));
        problem.setTitle("Authentication required");
        problem.setDetail("인증이 필요한 리소스입니다.");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", DEFAULT_AUTH_ERROR_CODE);
        problem.setProperty("loginContext", LoginContext.fromRequestUri(request.getRequestURI()).name());
        problem.setProperty("timestamp", OffsetDateTime.now().toString());

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        this.objectMapper.writeValue(response.getWriter(), problem);
    }
}
