package kr.echoturtle.auth.infrastructure.oauth;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Kakao OAuth 2.0 provider 설정 바인딩 record.
 *
 * @param clientId     Kakao REST API 키
 * @param clientSecret Kakao Client Secret
 * @param tokenUri     토큰 교환 URI
 * @param userInfoUri  사용자 정보 URI
 * @since 2026-05-10
 */
@Validated
@ConfigurationProperties(prefix = "app.security.oauth.kakao")
public record KakaoOAuthProperties(
        @NotBlank String clientId,
        @NotBlank String clientSecret,
        @NotBlank String tokenUri,
        @NotBlank String userInfoUri
) {}
