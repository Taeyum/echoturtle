package kr.echoturtle.monolithicapp.auth.infrastructure.oauth;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Google OAuth 2.0 provider 설정 바인딩 record.
 *
 * <p>{@code app.security.oauth.google.*} 프로퍼티를 바인딩한다.</p>
 *
 * @param clientId    Google OAuth 2.0 Client ID
 * @param clientSecret Google OAuth 2.0 Client Secret
 * @param tokenUri    토큰 교환 URI (기본: https://oauth2.googleapis.com/token)
 * @param userInfoUri 사용자 정보 URI (기본: https://openidconnect.googleapis.com/v1/userinfo)
 * @since 2026-04-23
 */
@Validated
@ConfigurationProperties(prefix = "app.security.oauth.google")
public record GoogleOAuthProperties(
        @NotBlank String clientId,
        @NotBlank String clientSecret,
        @NotBlank String tokenUri,
        @NotBlank String userInfoUri
) {}
