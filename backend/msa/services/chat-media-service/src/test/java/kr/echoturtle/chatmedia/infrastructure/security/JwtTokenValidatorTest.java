package kr.echoturtle.chatmedia.infrastructure.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.MessagingException;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * JwtTokenValidator 단위 테스트.
 *
 * <p>테스트 비율: Happy 40 : Edge 30 : Negative 30</p>
 *
 * @since 2026-05-19
 */
@DisplayName("JwtTokenValidator")
class JwtTokenValidatorTest {

    private static final String ISSUER = "http://auth-service:8080";
    private static final String AUDIENCE = "turtle-api";
    private static final String KID = "test-kid";

    private RSAKey rsaKey;
    private RSASSASigner signer;
    private JwksClient mockJwksClient;
    private JwksProperties properties;
    private JwtTokenValidator validator;

    @BeforeEach
    void setUp() throws Exception {
        final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        final KeyPair kp = gen.generateKeyPair();
        this.rsaKey = new RSAKey.Builder((RSAPublicKey) kp.getPublic())
                .privateKey((RSAPrivateKey) kp.getPrivate())
                .keyID(KID)
                .build();
        this.signer = new RSASSASigner(this.rsaKey);

        this.properties = new JwksProperties(ISSUER, AUDIENCE, "http://jwks-uri", 600L);
        this.mockJwksClient = mock(JwksClient.class);

        final RSASSAVerifier verifier = new RSASSAVerifier(this.rsaKey.toRSAPublicKey());
        given(this.mockJwksClient.verifiers()).willReturn(Map.of(KID, verifier));

        this.validator = new JwtTokenValidator(this.mockJwksClient, this.properties);
    }

    // ─────────────────────────────────────────────────────────────────
    // Happy Path
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("유효한 RS256 토큰 → JwtClaims 정상 반환")
        void validateAccess_validToken_returnsJwtClaims() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            final String token = buildToken(userId, ISSUER, AUDIENCE, Instant.now().plusSeconds(3600));

            // When
            final JwtClaims claims = validator.validateAccess(token);

            // Then
            assertThat(claims.sub()).isEqualTo(userId);
            assertThat(claims.role()).isEqualTo("USER");
            assertThat(claims.accountState()).isEqualTo("ACTIVE");
            assertThat(claims.kid()).isEqualTo(KID);
        }

        @Test
        @DisplayName("guestId null 인 토큰 → JwtClaims.guestId null")
        void validateAccess_noGuestId_claimsGuestIdNull() throws Exception {
            // Given
            final String token = buildToken(UUID.randomUUID(), ISSUER, AUDIENCE, Instant.now().plusSeconds(3600));

            // When
            final JwtClaims claims = validator.validateAccess(token);

            // Then
            assertThat(claims.guestId()).isNull();
        }

        @Test
        @DisplayName("guestId 있는 토큰 → JwtClaims.guestId 정상 반환")
        void validateAccess_withGuestId_claimsGuestIdPresent() throws Exception {
            // Given
            final UUID guestId = UUID.randomUUID();
            final String token = buildTokenWithGuestId(
                    UUID.randomUUID(), ISSUER, AUDIENCE, Instant.now().plusSeconds(3600), guestId);

            // When
            final JwtClaims claims = validator.validateAccess(token);

            // Then
            assertThat(claims.guestId()).isEqualTo(guestId);
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Edge Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("만료 1초 전 토큰 → 검증 성공")
        void validateAccess_oneSecondBeforeExp_success() throws Exception {
            // Given
            final String token = buildToken(
                    UUID.randomUUID(), ISSUER, AUDIENCE, Instant.now().plusSeconds(1));

            // When & Then: 예외 없이 성공
            assertThat(validator.validateAccess(token)).isNotNull();
        }
    }

    // ─────────────────────────────────────────────────────────────────
    // Negative Case
    // ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Case")
    class NegativeCase {

        @Test
        @DisplayName("만료된 토큰 → MessagingException")
        void validateAccess_expiredToken_throwsMessagingException() throws Exception {
            // Given
            final String token = buildToken(
                    UUID.randomUUID(), ISSUER, AUDIENCE, Instant.now().minusSeconds(1));

            // When & Then
            assertThatThrownBy(() -> validator.validateAccess(token))
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("만료");
        }

        @Test
        @DisplayName("wrong issuer → MessagingException")
        void validateAccess_wrongIssuer_throwsMessagingException() throws Exception {
            // Given
            final String token = buildToken(
                    UUID.randomUUID(), "https://wrong-issuer.com", AUDIENCE,
                    Instant.now().plusSeconds(3600));

            // When & Then
            assertThatThrownBy(() -> validator.validateAccess(token))
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("issuer");
        }

        @Test
        @DisplayName("wrong audience → MessagingException")
        void validateAccess_wrongAudience_throwsMessagingException() throws Exception {
            // Given
            final String token = buildToken(
                    UUID.randomUUID(), ISSUER, "wrong-audience",
                    Instant.now().plusSeconds(3600));

            // When & Then
            assertThatThrownBy(() -> validator.validateAccess(token))
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("audience");
        }

        @Test
        @DisplayName("알 수 없는 kid → MessagingException")
        void validateAccess_unknownKid_throwsMessagingException() throws Exception {
            // Given: verifiers 에 없는 kid 로 서명
            final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            final KeyPair altKp = gen.generateKeyPair();
            final RSAKey altKey = new RSAKey.Builder((RSAPublicKey) altKp.getPublic())
                    .privateKey((RSAPrivateKey) altKp.getPrivate())
                    .keyID("unknown-kid")
                    .build();
            final RSASSASigner altSigner = new RSASSASigner(altKey);

            final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(UUID.randomUUID().toString())
                    .jwtID(UUID.randomUUID().toString())
                    .issuer(ISSUER)
                    .audience(AUDIENCE)
                    .issueTime(Date.from(Instant.now()))
                    .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                    .build();
            final SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("unknown-kid").build(),
                    claims);
            jwt.sign(altSigner);

            // When & Then
            assertThatThrownBy(() -> validator.validateAccess(jwt.serialize()))
                    .isInstanceOf(MessagingException.class)
                    .hasMessageContaining("kid");
        }

        @Test
        @DisplayName("잘못된 서명 → MessagingException")
        void validateAccess_wrongSignature_throwsMessagingException() throws Exception {
            // Given: 다른 키로 서명하되 kid 는 정상으로 설정
            final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            final KeyPair altKp = gen.generateKeyPair();
            final RSAKey altKey = new RSAKey.Builder((RSAPublicKey) altKp.getPublic())
                    .privateKey((RSAPrivateKey) altKp.getPrivate())
                    .keyID(KID)   // kid 는 정상이지만 실제 키가 다름
                    .build();
            final RSASSASigner altSigner = new RSASSASigner(altKey);

            final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(UUID.randomUUID().toString())
                    .jwtID(UUID.randomUUID().toString())
                    .issuer(ISSUER)
                    .audience(AUDIENCE)
                    .issueTime(Date.from(Instant.now()))
                    .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                    .build();
            final SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KID).build(),
                    claims);
            jwt.sign(altSigner);

            // When & Then
            assertThatThrownBy(() -> validator.validateAccess(jwt.serialize()))
                    .isInstanceOf(MessagingException.class);
        }

        @Test
        @DisplayName("malformed token 문자열 → MessagingException")
        void validateAccess_malformedToken_throwsMessagingException() {
            assertThatThrownBy(() -> validator.validateAccess("NOT.A.VALID.JWT"))
                    .isInstanceOf(MessagingException.class);
        }
    }

    private String buildToken(
            final UUID userId,
            final String issuer,
            final String audience,
            final Instant exp
    ) throws Exception {
        final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(userId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience(audience)
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(exp))
                .claim("role", "USER")
                .claim("accountState", "ACTIVE")
                .build();
        final SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KID).build(),
                claims);
        jwt.sign(signer);
        return jwt.serialize();
    }

    private String buildTokenWithGuestId(
            final UUID userId,
            final String issuer,
            final String audience,
            final Instant exp,
            final UUID guestId
    ) throws Exception {
        final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(userId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience(audience)
                .issueTime(Date.from(Instant.now()))
                .expirationTime(Date.from(exp))
                .claim("role", "USER")
                .claim("accountState", "ACTIVE")
                .claim("guestId", guestId.toString())
                .build();
        final SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KID).build(),
                claims);
        jwt.sign(signer);
        return jwt.serialize();
    }
}
