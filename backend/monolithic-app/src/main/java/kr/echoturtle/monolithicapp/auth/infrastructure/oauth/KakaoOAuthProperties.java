package kr.echoturtle.monolithicapp.auth.infrastructure.oauth;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Kakao OAuth 2.0 provider 설정 바인딩 record.
 *
 * <p>{@code app.security.oauth.kakao.*} 프로퍼티를 바인딩한다.</p>
 *
 * @param clientId    Kakao REST API 키
 * @param clientSecret Kakao Client Secret
 * @param tokenUri    토큰 교환 URI (기본: https://kauth.kakao.com/oauth/token)
 * @param userInfoUri 사용자 정보 URI (기본: https://kapi.kakao.com/v2/user/me)
 * @since 2026-04-23
 */
@Validated
@ConfigurationProperties(prefix = "app.security.oauth.kakao")
public record KakaoOAuthProperties(
        @NotBlank String clientId,
        @NotBlank String clientSecret,
        @NotBlank String tokenUri,
        @NotBlank String userInfoUri
) {}
