package kr.echoturtle.monolithicapp.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.api.LoginContext;
import kr.echoturtle.monolithicapp.common.error.CommonErrorCode;
import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.time.OffsetDateTime;

/**
 * 인가 실패 시 RFC 9457 ProblemDetail 형식으로 403 응답을 작성한다.
 *
 * <p>게스트 주체({@link GuestPrincipal})이면 {@link AuthErrorCode#GUEST_FORBIDDEN},
 * 그 외 인증된 사용자이면 {@link CommonErrorCode#FORBIDDEN} 으로 구분하여 응답한다.</p>
 *
 * @since 2026-04-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommonAccessDeniedHandler implements AccessDeniedHandler {

    private static final String ERROR_TYPE_BASE = "https://errors.echoturtle.kr/";

    private final ObjectMapper objectMapper;

    /**
     * 403 응답을 생성한다.
     *
     * <p>주체가 {@link GuestPrincipal} 인 경우 게스트 전용 에러 코드를 사용하고,
     * 그렇지 않으면 공통 FORBIDDEN 코드를 사용한다.
     * 응답 본문에는 {@code loginContext} 필드를 포함하여 클라이언트가
     * 로그인 후 적절한 화면으로 복귀할 수 있도록 안내한다.</p>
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

        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        final ErrorCode code = (auth != null && auth.getPrincipal() instanceof GuestPrincipal)
                ? AuthErrorCode.GUEST_FORBIDDEN
                : CommonErrorCode.FORBIDDEN;

        final ProblemDetail problem = ProblemDetail.forStatus(code.status());
        problem.setType(URI.create(ERROR_TYPE_BASE + code.code()));
        problem.setTitle("Forbidden");
        problem.setDetail(code.message());
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code.code());
        problem.setProperty("loginContext", LoginContext.fromRequestUri(request.getRequestURI()).name());
        problem.setProperty("timestamp", OffsetDateTime.now().toString());

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        this.objectMapper.writeValue(response.getWriter(), problem);
    }
}
