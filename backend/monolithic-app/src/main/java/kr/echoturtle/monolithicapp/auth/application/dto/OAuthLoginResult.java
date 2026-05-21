package kr.echoturtle.monolithicapp.auth.application.dto;

import kr.echoturtle.monolithicapp.auth.api.dto.AuthSessionResponse;

/**
 * OAuth 로그인 UseCase 처리 결과를 담는 내부 전달 객체.
 *
 * <p>응답 DTO({@link AuthSessionResponse})와 Refresh Token 을 분리하여 반환한다.
 * Controller 는 {@link #newRefreshToken()} 을 Cookie 부착에 사용하고,
 * {@link #response()} 만 응답 body 로 직렬화한다.</p>
 *
 * @param response              클라이언트에 반환할 세션 응답 DTO ({@code refreshToken} 필드 없음)
 * @param newRefreshToken       발급된 새 Refresh JWT (Cookie 부착 전용 — body 에 포함하지 않는다)
 * @param invalidateGuestSession 게스트 세션 쿠키를 만료시켜야 하는지 여부
 * @since 2026-04-30
 */
public record OAuthLoginResult(
        AuthSessionResponse response,
        String newRefreshToken,
        boolean invalidateGuestSession
) {}
