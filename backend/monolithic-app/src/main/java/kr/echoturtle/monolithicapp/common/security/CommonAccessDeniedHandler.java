package kr.echoturtle.monolithicapp.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.time.OffsetDateTime;

/**
 * 인가 실패 시 RFC 9457 ProblemDetail 형식으로 403 응답을 작성한다.
 *
 * <p>설계 근거: docs/03_security.md §6</p>
 *
 * @since 2026-04-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommonAccessDeniedHandler implements AccessDeniedHandler {

    private static final String DEFAULT_FORBIDDEN_CODE = "AUTH_FORBIDDEN";
    private static final String ERROR_TYPE_BASE = "https://errors.echoturtle.kr/";

    private final ObjectMapper objectMapper;

    /**
     * 403 응답을 생성한다.
     *
     * @param request  요청
     * @param response 응답
     * @param ex       인가 예외
     * @throws IOException I/O 예외
     */
    @Override
    public void handle(final HttpServletRequest request,
                       final HttpServletResponse response,
                       final AccessDeniedException ex) throws IOException {
        log.debug("인가 거부: path={}, message={}", request.getRequestURI(), ex.getMessage());

        final ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        problem.setType(URI.create(ERROR_TYPE_BASE + DEFAULT_FORBIDDEN_CODE));
        problem.setTitle("Forbidden");
        problem.setDetail("해당 리소스에 접근할 권한이 없습니다.");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", DEFAULT_FORBIDDEN_CODE);
        problem.setProperty("timestamp", OffsetDateTime.now().toString());

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        this.objectMapper.writeValue(response.getWriter(), problem);
    }
}
