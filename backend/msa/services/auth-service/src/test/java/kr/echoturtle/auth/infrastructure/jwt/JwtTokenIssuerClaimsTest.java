package kr.echoturtle.auth.infrastructure.jwt;

import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JwtTokenIssuer C-5 클레임 검증 단위 테스트.
 *
 * <p>Gateway JwtDecoderConfig 와 동일한 issuer/audience 가 Access Token 에 포함되는지 확인한다.</p>
 */
class JwtTokenIssuerClaimsTest {

    static JwtTokenIssuer issuer;
    static JwtKeyProperties props;

    @BeforeAll
    static void setUp() throws Exception {
        final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        final KeyPair kp = gen.generateKeyPair();
        final RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                .privateKey((RSAPrivateKey) kp.getPrivate())
                .keyID("test-key-1")
                .build();

        props = new JwtKeyProperties(
                "http://auth-service:8080",
                "turtle-api",
                "test-key-1",
                null,
                null,
                3600L,
                1209600L
        );
        issuer = new JwtTokenIssuer(props, new RSASSASigner(rsaKey));
    }

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: iss / aud claim 정합")
    class HappyPath {

        @Test
        @DisplayName("C-5: Access Token 의 iss 클레임은 Gateway issuer 와 동일하다")
        void accessToken_issuerClaimMatchesGateway() throws Exception {
            final String jwt = issuer.issueAccess(UUID.randomUUID(), "USER", "REGISTERED", null);
            final JWTClaimsSet claims = SignedJWT.parse(jwt).getJWTClaimsSet();
            assertThat(claims.getIssuer()).isEqualTo("http://auth-service:8080");
        }

        @Test
        @DisplayName("C-5: Access Token 의 aud 클레임은 Gateway audience 와 동일하다")
        void accessToken_audienceClaimMatchesGateway() throws Exception {
            final String jwt = issuer.issueAccess(UUID.randomUUID(), "USER", "REGISTERED", null);
            final JWTClaimsSet claims = SignedJWT.parse(jwt).getJWTClaimsSet();
            assertThat(claims.getAudience()).contains("turtle-api");
        }

        @Test
        @DisplayName("Access Token 의 sub 클레임은 userId 와 동일하다")
        void accessToken_subjectEqualsUserId() throws Exception {
            final UUID userId = UUID.randomUUID();
            final String jwt = issuer.issueAccess(userId, "USER", "REGISTERED", null);
            final JWTClaimsSet claims = SignedJWT.parse(jwt).getJWTClaimsSet();
            assertThat(UUID.fromString(claims.getSubject())).isEqualTo(userId);
        }

        @Test
        @DisplayName("Access Token 에 role 과 accountState 클레임이 포함된다")
        void accessToken_containsRoleAndAccountStateClaims() throws Exception {
            final String jwt = issuer.issueAccess(UUID.randomUUID(), "ADMIN", "REGISTERED", null);
            final JWTClaimsSet claims = SignedJWT.parse(jwt).getJWTClaimsSet();
            assertThat(claims.getClaim("role")).isEqualTo("ADMIN");
            assertThat(claims.getClaim("accountState")).isEqualTo("REGISTERED");
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: guestId claim")
    class EdgeCase {

        @Test
        @DisplayName("guestId null 이면 guestId 클레임이 null 이다")
        void accessToken_nullGuestId_guestIdClaimIsNull() throws Exception {
            final String jwt = issuer.issueAccess(UUID.randomUUID(), "USER", "REGISTERED", null);
            final JWTClaimsSet claims = SignedJWT.parse(jwt).getJWTClaimsSet();
            assertThat(claims.getClaim("guestId")).isNull();
        }

        @Test
        @DisplayName("guestId 있으면 guestId 클레임에 UUID 문자열이 포함된다")
        void accessToken_withGuestId_guestIdClaimIsUuidString() throws Exception {
            final UUID guestId = UUID.randomUUID();
            final String jwt = issuer.issueAccess(UUID.randomUUID(), "USER", "REGISTERED", guestId);
            final JWTClaimsSet claims = SignedJWT.parse(jwt).getJWTClaimsSet();
            assertThat(UUID.fromString((String) claims.getClaim("guestId"))).isEqualTo(guestId);
        }

        @Test
        @DisplayName("Refresh Token 에는 aud 클레임이 포함되지 않는다 (Gateway 검증 대상 외)")
        void refreshToken_noAudienceClaim() throws Exception {
            final IssuedRefresh refresh = issuer.issueRefresh(UUID.randomUUID(), UUID.randomUUID());
            final JWTClaimsSet claims = SignedJWT.parse(refresh.token()).getJWTClaimsSet();
            // Refresh Token 은 aud 미설정 — audience 리스트가 비어있다
            assertThat(claims.getAudience()).isEmpty();
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: 설정 불일치 시나리오")
    class NegativeTest {

        @Test
        @DisplayName("issuer 가 다른 설정이면 발급된 JWT 의 iss 가 다르다")
        void accessToken_differentIssuer_claimDiffers() throws Exception {
            final JwtKeyProperties altProps = new JwtKeyProperties(
                    "https://wrong-issuer.com",
                    "turtle-api",
                    "test-key-1",
                    null,
                    null,
                    3600L,
                    1209600L
            );
            final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            final KeyPair kp = gen.generateKeyPair();
            final RSAKey altKey = new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                    .privateKey((RSAPrivateKey) kp.getPrivate())
                    .keyID("test-key-1")
                    .build();
            final JwtTokenIssuer altIssuer = new JwtTokenIssuer(altProps, new RSASSASigner(altKey));

            final String jwt = altIssuer.issueAccess(UUID.randomUUID(), "USER", "REGISTERED", null);
            final JWTClaimsSet claims = SignedJWT.parse(jwt).getJWTClaimsSet();
            assertThat(claims.getIssuer()).isNotEqualTo("http://auth-service:8080");
        }
    }
}
