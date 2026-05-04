package kr.echoturtle.monolithicapp.auth.api.dto;

/**
 * 테스트용 Access JWT 발급 응답.
 *
 * @param accessToken 발급된 Access JWT
 * @param tokenType   토큰 타입
 * @param expiresIn   Access Token 유효 시간(초)
 * @since 2026-05-04
 */
public record TestAuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {

    /**
     * Bearer 토큰 응답을 생성한다.
     *
     * @param accessToken 발급된 Access JWT
     * @param expiresIn   유효 시간(초)
     * @return Bearer 응답
     */
    public static TestAuthTokenResponse bearer(final String accessToken, final long expiresIn) {
        return new TestAuthTokenResponse(accessToken, "Bearer", expiresIn);
    }
}
