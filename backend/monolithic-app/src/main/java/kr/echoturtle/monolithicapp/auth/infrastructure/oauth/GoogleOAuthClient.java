package kr.echoturtle.monolithicapp.auth.infrastructure.oauth;

import kr.echoturtle.monolithicapp.auth.application.OAuthClient;
import kr.echoturtle.monolithicapp.auth.application.OAuthUserInfo;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Google OAuth 2.0 Authorization Code 교환 클라이언트.
 *
 * <p>POST {@code oauth2.googleapis.com/token} -> access_token 획득 후
 * GET {@code openidconnect.googleapis.com/v1/userinfo} 로 사용자 정보를 조회한다.</p>
 *
 * <p>설계 근거: docs/03_security.md §4.2</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Component
@EnableConfigurationProperties(GoogleOAuthProperties.class)
@RequiredArgsConstructor
public class GoogleOAuthClient implements OAuthClient {

    private final GoogleOAuthProperties props;
    private final RestClient restClient;

    /**
     * 지원 provider 식별자를 반환한다.
     *
     * @return "GOOGLE"
     */
    @Override
    public String provider() {
        return "GOOGLE";
    }

    /**
     * Google authorization code를 교환하여 사용자 정보를 반환한다.
     *
     * @param code        authorization code
     * @param redirectUri 리다이렉트 URI
     * @return {@link OAuthUserInfo} Google 사용자 정보
     * @throws BusinessException Google 토큰 교환 또는 사용자 정보 조회 실패 시 (AUTH_003)
     */
    @Override
    @SuppressWarnings("unchecked")
    public OAuthUserInfo exchange(final String code, final String redirectUri) {
        final MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", this.props.clientId());
        form.add("client_secret", this.props.clientSecret());
        form.add("redirect_uri", redirectUri);
        form.add("code", code);

        final Map<String, Object> tokenRes;
        try {
            tokenRes = this.restClient.post()
                    .uri(this.props.tokenUri())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
        } catch (final Exception e) {
            log.error("[Google] 토큰 교환 실패: {}", e.getMessage());
            throw new BusinessException(AuthErrorCode.OAUTH_EXCHANGE_FAILED, "Google token exchange 실패");
        }

        if (tokenRes == null) {
            log.error("[Google] 토큰 응답 없음 (null body)");
            throw new BusinessException(AuthErrorCode.OAUTH_EXCHANGE_FAILED, "Google token 응답 없음");
        }
        if (tokenRes.containsKey("error")) {
            final String providerError = String.valueOf(tokenRes.get("error"));
            log.error("[Google] provider 오류 응답: error={}", providerError);
            throw new BusinessException(AuthErrorCode.OAUTH_PROVIDER_ERROR, "Google provider error: " + providerError);
        }
        final String accessToken = (String) tokenRes.get("access_token");
        if (accessToken == null || accessToken.isBlank()) {
            log.error("[Google] access_token 누락: response={}", tokenRes);
            throw new BusinessException(AuthErrorCode.OAUTH_PROVIDER_ERROR, "Google access_token이 응답에 없습니다");
        }

        final Map<String, Object> me;
        try {
            me = this.restClient.get()
                    .uri(this.props.userInfoUri())
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);
        } catch (final Exception e) {
            log.error("[Google] 사용자 정보 조회 실패: {}", e.getMessage());
            throw new BusinessException(AuthErrorCode.OAUTH_EXCHANGE_FAILED, "Google userinfo 조회 실패");
        }

        return new OAuthUserInfo(
                "GOOGLE",
                (String) me.get("sub"),
                (String) me.get("email"),
                (String) me.get("name"),
                (String) me.get("picture"));
    }
}
