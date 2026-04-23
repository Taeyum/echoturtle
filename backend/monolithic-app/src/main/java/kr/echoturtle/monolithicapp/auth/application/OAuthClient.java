package kr.echoturtle.monolithicapp.auth.application;

/**
 * OAuth 2.0 Authorization Code 교환 클라이언트 인터페이스.
 *
 * <p>구현체(Kakao/Google)는 {@code auth.infrastructure.oauth} 패키지에 위치한다.
 * {@link OAuthClientRegistry}가 provider 이름으로 구현체를 조회한다.</p>
 *
 * @since 2026-04-23
 */
public interface OAuthClient {

    /**
     * authorization code와 redirectUri를 provider에 교환하여 사용자 정보를 반환한다.
     *
     * @param code        authorization code
     * @param redirectUri 리다이렉트 URI
     * @return {@link OAuthUserInfo} 사용자 정보
     */
    OAuthUserInfo exchange(String code, String redirectUri);

    /**
     * 지원 provider 식별자를 반환한다 (KAKAO/GOOGLE).
     *
     * @return provider 식별자 (대문자)
     */
    String provider();
}
