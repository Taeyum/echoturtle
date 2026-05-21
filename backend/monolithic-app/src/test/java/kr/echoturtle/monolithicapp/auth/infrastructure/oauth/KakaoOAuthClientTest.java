package kr.echoturtle.monolithicapp.auth.infrastructure.oauth;

import kr.echoturtle.monolithicapp.auth.application.OAuthUserInfo;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.mock;

/**
 * {@link KakaoOAuthClient} OAuth 토큰 응답 검증 로직 단위 테스트.
 *
 * <p>error 필드 존재, access_token null, access_token blank 케이스와
 * 정상 응답 케이스를 검증한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("KakaoOAuthClient")
class KakaoOAuthClientTest {

    @Mock(answer = RETURNS_DEEP_STUBS)
    private RestClient restClient;

    private KakaoOAuthClient kakaoOAuthClient;

    @BeforeEach
    void setUp() {
        final KakaoOAuthProperties props = new KakaoOAuthProperties(
                "test-client-id",
                "test-client-secret",
                "https://kauth.kakao.com/oauth/token",
                "https://kapi.kakao.com/v2/user/me"
        );
        this.kakaoOAuthClient = new KakaoOAuthClient(props, this.restClient);
    }

    @Nested
    @DisplayName("정상 케이스")
    class HappyPath {

        @Test
        @DisplayName("유효한 authorization code로 OAuthUserInfo를 반환한다")
        void exchange_withValidCode_returnsUserInfo() {
            // Given
            final Map<String, Object> tokenRes = Map.of(
                    "access_token", "valid-kakao-access-token",
                    "token_type", "bearer"
            );
            final Map<String, Object> profile = Map.of(
                    "nickname", "카카오유저",
                    "profile_image_url", "https://k.kakaocdn.net/photo.jpg"
            );
            final Map<String, Object> kakaoAccount = Map.of(
                    "email", "kakao@example.com",
                    "profile", profile
            );
            final Map<String, Object> userInfoRes = Map.of(
                    "id", 123456789L,
                    "kakao_account", kakaoAccount
            );

            given(restClient.post()
                    .uri(anyString())
                    .contentType(any(MediaType.class))
                    .body(any(MultiValueMap.class))
                    .retrieve()
                    .body(Map.class))
                    .willReturn(tokenRes);

            // GET 체인: varargs header(String, String...) deep stub 한계 우회를 위해
            // BDD 스타일로 get() → getSpec, uri() → headerSpec, header().retrieve().body() 순으로 분리 stub
            final RestClient.RequestHeadersUriSpec<?> getSpec = mock(RestClient.RequestHeadersUriSpec.class, RETURNS_DEEP_STUBS);
            final RestClient.RequestHeadersSpec<?> headerSpec = mock(RestClient.RequestHeadersSpec.class, RETURNS_DEEP_STUBS);
            willReturn(getSpec).given(restClient).get();
            willReturn(headerSpec).given(getSpec).uri(anyString());
            given(headerSpec.header(anyString(), anyString())
                    .retrieve()
                    .body(Map.class))
                    .willReturn(userInfoRes);

            // When
            final OAuthUserInfo result = kakaoOAuthClient.exchange("code-abc", "https://redirect.uri");

            // Then
            assertThat(result.provider()).isEqualTo("KAKAO");
            assertThat(result.externalId()).isEqualTo("123456789"); // String.valueOf(123456789L)
            assertThat(result.email()).isEqualTo("kakao@example.com");
            assertThat(result.nickname()).isEqualTo("카카오유저");
        }
    }

    @Nested
    @DisplayName("OAuth provider 오류 응답")
    class ProviderErrorResponse {

        @Test
        @DisplayName("error 필드가 있는 200 OK 응답 시 OAUTH_PROVIDER_ERROR 예외를 발생시킨다")
        void exchange_whenProviderReturnsErrorField_throwsProviderError() {
            // Given
            final Map<String, Object> errorRes = Map.of(
                    "error", "KOE320",
                    "error_description", "invalid_grant"
            );

            given(restClient.post()
                    .uri(anyString())
                    .contentType(any(MediaType.class))
                    .body(any(MultiValueMap.class))
                    .retrieve()
                    .body(Map.class))
                    .willReturn(errorRes);

            // When & Then
            assertThatThrownBy(() -> kakaoOAuthClient.exchange("expired-code", "https://redirect.uri"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.OAUTH_PROVIDER_ERROR);
                    });
        }

        @Test
        @DisplayName("access_token이 null인 응답 시 OAUTH_PROVIDER_ERROR 예외를 발생시킨다")
        void exchange_whenAccessTokenIsNull_throwsProviderError() {
            // Given
            final Map<String, Object> tokenResWithoutToken = new HashMap<>();
            tokenResWithoutToken.put("token_type", "bearer");

            given(restClient.post()
                    .uri(anyString())
                    .contentType(any(MediaType.class))
                    .body(any(MultiValueMap.class))
                    .retrieve()
                    .body(Map.class))
                    .willReturn(tokenResWithoutToken);

            // When & Then
            assertThatThrownBy(() -> kakaoOAuthClient.exchange("code-no-token", "https://redirect.uri"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.OAUTH_PROVIDER_ERROR);
                    });
        }

        @Test
        @DisplayName("access_token이 blank인 응답 시 OAUTH_PROVIDER_ERROR 예외를 발생시킨다")
        void exchange_whenAccessTokenIsBlank_throwsProviderError() {
            // Given
            final Map<String, Object> tokenResBlank = Map.of(
                    "access_token", ""
            );

            given(restClient.post()
                    .uri(anyString())
                    .contentType(any(MediaType.class))
                    .body(any(MultiValueMap.class))
                    .retrieve()
                    .body(Map.class))
                    .willReturn(tokenResBlank);

            // When & Then
            assertThatThrownBy(() -> kakaoOAuthClient.exchange("code-blank-token", "https://redirect.uri"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.OAUTH_PROVIDER_ERROR);
                    });
        }
    }

    @Nested
    @DisplayName("네트워크 오류")
    class NetworkFailure {

        @Test
        @DisplayName("토큰 교환 HTTP 호출 실패 시 OAUTH_EXCHANGE_FAILED 예외를 발생시킨다")
        void exchange_whenHttpCallFails_throwsExchangeFailed() {
            // Given
            given(restClient.post()
                    .uri(anyString())
                    .contentType(any(MediaType.class))
                    .body(any(MultiValueMap.class))
                    .retrieve()
                    .body(Map.class))
                    .willThrow(new RuntimeException("Connection timeout"));

            // When & Then
            assertThatThrownBy(() -> kakaoOAuthClient.exchange("code-abc", "https://redirect.uri"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.OAUTH_EXCHANGE_FAILED);
                    });
        }

        @Test
        @DisplayName("토큰 응답 body가 null이면 OAUTH_EXCHANGE_FAILED 예외를 발생시킨다")
        void exchange_whenTokenResponseIsNull_throwsExchangeFailed() {
            // Given — RestClient가 null body를 반환하는 경우 (204 No Content 또는 Content-Type 불일치)
            given(restClient.post()
                    .uri(anyString())
                    .contentType(any(MediaType.class))
                    .body(any(MultiValueMap.class))
                    .retrieve()
                    .body(Map.class))
                    .willReturn(null);

            // When & Then
            assertThatThrownBy(() -> kakaoOAuthClient.exchange("code-abc", "https://redirect.uri"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.OAUTH_EXCHANGE_FAILED);
                    });
        }
    }
}
