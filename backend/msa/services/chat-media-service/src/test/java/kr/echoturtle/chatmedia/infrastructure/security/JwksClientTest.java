package kr.echoturtle.chatmedia.infrastructure.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.MessagingException;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * JwksClient 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@DisplayName("JwksClient")
class JwksClientTest {

    private static final String ISSUER = "http://auth-service:8080";
    private static final String AUDIENCE = "turtle-api";
    private static final String JWKS_URI = "http://auth-service:8080/.well-known/jwks.json";
    private static final long CACHE_TTL = 600L;

    private JwksProperties properties;
    private HttpClient mockHttpClient;

    @BeforeEach
    void setUp() {
        this.properties = new JwksProperties(ISSUER, AUDIENCE, JWKS_URI, CACHE_TTL);
        this.mockHttpClient = mock(HttpClient.class);
    }

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("유효한 JWKS JSON 응답 → verifiers 맵 반환")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_validJwks_returnsMap() throws Exception {
            // Given
            final RSAKey rsaKey = generateRsaKey("test-kid");
            final String jwksJson = new JWKSet(rsaKey.toPublicJWK()).toString();
            final HttpResponse<String> response = mock(HttpResponse.class);
            doReturn(200).when(response).statusCode();
            doReturn(jwksJson).when(response).body();
            doReturn(response).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(properties, mockHttpClient);

            // When
            final var verifiers = client.verifiers();

            // Then
            assertThat(verifiers).containsKey("test-kid");
        }

        @Test
        @DisplayName("TTL 내 두 번째 호출 → HTTP 재fetch 없이 캐시 반환")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_withinTtl_cacheHit() throws Exception {
            // Given
            final RSAKey rsaKey = generateRsaKey("cached-kid");
            final String jwksJson = new JWKSet(rsaKey.toPublicJWK()).toString();
            final HttpResponse<String> response = mock(HttpResponse.class);
            doReturn(200).when(response).statusCode();
            doReturn(jwksJson).when(response).body();
            doReturn(response).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(properties, mockHttpClient);

            // When
            client.verifiers();
            client.verifiers();

            // Then: HTTP 호출 1회만 (두 번째는 캐시)
            verify(mockHttpClient, times(1)).send(any(HttpRequest.class), any());
        }

        @Test
        @DisplayName("복수 RSA kid → 모든 kid가 맵에 포함됨")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_multipleKeys_allKidsPresent() throws Exception {
            // Given
            final RSAKey key1 = generateRsaKey("kid-1");
            final RSAKey key2 = generateRsaKey("kid-2");
            final String jwksJson = new JWKSet(
                    List.of(key1.toPublicJWK(), key2.toPublicJWK())
            ).toString();
            final HttpResponse<String> response = mock(HttpResponse.class);
            doReturn(200).when(response).statusCode();
            doReturn(jwksJson).when(response).body();
            doReturn(response).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(properties, mockHttpClient);

            // When
            final var verifiers = client.verifiers();

            // Then
            assertThat(verifiers).containsKeys("kid-1", "kid-2");
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("TTL 1초 설정 초기 fetch → 1회 HTTP 호출")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_shortTtl_fetchOnFirstCall() throws Exception {
            // Given: TTL = 1초
            final JwksProperties shortTtlProps = new JwksProperties(ISSUER, AUDIENCE, JWKS_URI, 1L);
            final RSAKey rsaKey = generateRsaKey("short-kid");
            final String jwksJson = new JWKSet(rsaKey.toPublicJWK()).toString();
            final HttpResponse<String> response = mock(HttpResponse.class);
            doReturn(200).when(response).statusCode();
            doReturn(jwksJson).when(response).body();
            doReturn(response).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(shortTtlProps, mockHttpClient);

            // When
            client.verifiers();

            // Then
            verify(mockHttpClient, times(1)).send(any(HttpRequest.class), any());
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("HTTP 500 응답 + 캐시 없음 → MessagingException (fail-closed)")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_http500NoCached_throwsMessagingException() throws Exception {
            // Given
            final HttpResponse<String> response = mock(HttpResponse.class);
            doReturn(500).when(response).statusCode();
            doReturn(response).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(properties, mockHttpClient);

            // When & Then
            assertThatThrownBy(client::verifiers)
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("JWKS fetch");
        }

        @Test
        @DisplayName("IOException + 캐시 없음 → MessagingException (fail-closed)")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_ioExceptionNoCached_throwsMessagingException() throws Exception {
            // Given
            doReturn(null).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());
            org.mockito.Mockito.doThrow(new java.io.IOException("connection refused"))
                    .when(mockHttpClient)
                    .send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(properties, mockHttpClient);

            // When & Then
            assertThatThrownBy(client::verifiers)
                    .isInstanceOf(MessagingException.class);
        }

        @Test
        @DisplayName("RSA 키 없는 JWKS 응답 → MessagingException (fail-closed)")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_emptyJwks_throwsMessagingException() throws Exception {
            // Given: RSA 키가 없는 빈 JWKS
            final String emptyJwks = "{\"keys\":[]}";
            final HttpResponse<String> response = mock(HttpResponse.class);
            doReturn(200).when(response).statusCode();
            doReturn(emptyJwks).when(response).body();
            doReturn(response).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(properties, mockHttpClient);

            // When & Then
            assertThatThrownBy(client::verifiers)
                    .isInstanceOf(MessagingException.class);
        }

        @Test
        @DisplayName("잘못된 JWKS JSON → MessagingException (fail-closed)")
        @SuppressWarnings({"unchecked", "rawtypes"})
        void verifiers_malformedJson_throwsMessagingException() throws Exception {
            // Given
            final HttpResponse<String> response = mock(HttpResponse.class);
            doReturn(200).when(response).statusCode();
            doReturn("NOT_VALID_JSON").when(response).body();
            doReturn(response).when(mockHttpClient).send(any(HttpRequest.class), (HttpResponse.BodyHandler) any());

            final JwksClient client = new JwksClient(properties, mockHttpClient);

            // When & Then
            assertThatThrownBy(client::verifiers)
                    .isInstanceOf(MessagingException.class);
        }
    }

    private RSAKey generateRsaKey(final String kid) throws Exception {
        final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        final KeyPair kp = gen.generateKeyPair();
        return new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                .privateKey((RSAPrivateKey) kp.getPrivate())
                .keyID(kid)
                .build();
    }
}
