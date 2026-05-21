package kr.echoturtle.auth.application.dto;

/**
 * OAuth 로그인 UseCase 처리 결과를 담는 내부 전달 객체.
 *
 * <p>Controller 는 {@link #newRefreshToken()} 을 Cookie 부착에 사용하고,
 * {@link #response()} 만 응답 body 로 직렬화한다.</p>
 *
 * @param response               클라이언트에 반환할 세션 응답 DTO
 * @param newRefreshToken        발급된 새 Refresh JWT (Cookie 부착 전용)
 * @param invalidateGuestSession 게스트 세션 쿠키를 만료시켜야 하는지 여부
 * @since 2026-05-10
 */
public record OAuthLoginResult(
        AuthSessionResponse response,
        String newRefreshToken,
        boolean invalidateGuestSession
) {}
