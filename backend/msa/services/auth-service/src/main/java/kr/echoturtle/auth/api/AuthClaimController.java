package kr.echoturtle.auth.api;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import kr.echoturtle.auth.application.AuthClaimService;
import kr.echoturtle.auth.application.dto.ClaimResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 게스트 자격 흡수 엔드포인트.
 *
 * <p>USER JWT + GUEST_SESSION 쿠키를 동시에 보유한 클라이언트가 호출하여
 * 게스트 자격을 등록 사용자에 흡수한다.
 * Gateway가 JWT를 검증하고 {@code X-User-Id} 헤더를 주입하므로
 * auth-service에서는 별도 JWT 검증 없이 헤더를 신뢰한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/auth/guest")
@RequiredArgsConstructor
public class AuthClaimController {

    private final AuthClaimService claimService;
    private final AuthCookieFactory cookieFactory;

    /**
     * 게스트 자격을 등록 사용자에 흡수한다.
     *
     * <p>처리 흐름:
     * <ol>
     *   <li>Gateway 주입 {@code X-User-Id} 헤더로 userId 추출</li>
     *   <li>요청 쿠키에서 {@code GUEST_SESSION} 추출</li>
     *   <li>AuthClaimService 위임</li>
     *   <li>GUEST_SESSION 쿠키 만료 처리 후 응답 반환</li>
     * </ol>
     * </p>
     *
     * @param userIdHeader Gateway 주입 사용자 ID (X-User-Id 헤더, USER 이상 JWT 필수)
     * @param request      쿠키 추출용 서블릿 요청
     * @param response     Set-Cookie 만료 헤더 부착용 서블릿 응답
     * @return 자격 흡수 응답 (claimedGuestId가 null이면 stale 쿠키 정리 응답)
     * @throws ResponseStatusException userId가 null이거나 유효하지 않은 UUID인 경우 (401 UNAUTHORIZED)
     */
    @PostMapping("/claim")
    public ResponseEntity<ClaimResponse> claim(
            @RequestHeader(value = "X-User-Id", required = false) final String userIdHeader,
            final HttpServletRequest request,
            final HttpServletResponse response
    ) {
        if (userIdHeader == null || userIdHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "X-User-Id 헤더가 없습니다");
        }
        final UUID userId;
        try {
            userId = UUID.fromString(userIdHeader);
        } catch (final IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "X-User-Id 헤더가 유효하지 않은 UUID 형식입니다");
        }

        final String guestCookieValue = resolveGuestCookie(request);
        final ClaimResponse result = this.claimService.claim(userId, guestCookieValue);

        if (result.invalidateGuestSession()) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireGuestCookie().toString());
        }
        return ResponseEntity.ok(result);
    }

    /**
     * 요청 쿠키에서 GUEST_SESSION 값을 추출한다.
     *
     * @param request 현재 HTTP 요청
     * @return GUEST_SESSION 쿠키 값 (없으면 null)
     */
    private String resolveGuestCookie(final HttpServletRequest request) {
        final Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (final Cookie cookie : cookies) {
            if (AuthCookieFactory.GUEST_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
