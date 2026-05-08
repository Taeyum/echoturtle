package kr.echoturtle.monolithicapp.auth.infrastructure.jwt;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link JwtTokenValidator} kid 기반 다중 키 검증 단위 테스트.
 *
 * <p>구 키(kid=old)와 신 키(kid=new) 두 verifier를 동시에 등록하여
 * key rotation overlap window 내 양쪽 토큰이 모두 검증 통과함을 확인한다.</p>
 *
 * @since 2026-05-08
 */
@DisplayName("JwtTokenValidator - 다중 kid 지원")
class JwtTokenValidatorTest {

    private static final String ISSUER = "echoturtle-test";
    private static final String KID_OLD = "key-2024";
    private static final String KID_NEW = "key-2026";
    private static final long ACCESS_TTL = 3600L;
    private static final long REFRESH_TTL = 1209600L;

    private static RSASSASigner signerOld;
    private static RSASSASigner signerNew;
    private static Map<String, RSASSAVerifier> verifiers;
    private static JwtKeyProperties props;

    @BeforeAll
    static void generateKeys() throws Exception {
        final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);

        final KeyPair pairOld = gen.generateKeyPair();
        final KeyPair pairNew = gen.generateKeyPair();

        signerOld = new RSASSASigner(pairOld.getPrivate());
        signerNew = new RSASSASigner(pairNew.getPrivate());

        final RSASSAVerifier verifierOld = new RSASSAVerifier((RSAPublicKey) pairOld.getPublic());
        final RSASSAVerifier verifierNew = new RSASSAVerifier((RSAPublicKey) pairNew.getPublic());

        verifiers = Map.of(
                KID_OLD, verifierOld,
                KID_NEW, verifierNew
        );

        props = new JwtKeyProperties(ISSUER, KID_NEW, null, null, ACCESS_TTL, REFRESH_TTL);
    }

    private JwtTokenValidator newValidator() {
        return new JwtTokenValidator(verifiers, props);
    }

    private String buildAccessToken(final RSASSASigner signer, final String kid,
            final UUID userId, final long expirationOffsetSeconds) throws Exception {
        final Instant now = Instant.now();
        final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(expirationOffsetSeconds)))
                .claim("role", "USER")
                .claim("accountState", "ACTIVE")
                .build();
        final JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(kid)
                .build();
        final SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(signer);
        return jwt.serialize();
    }

    private String buildRefreshToken(final RSASSASigner signer, final String kid,
            final UUID userId, final long expirationOffsetSeconds) throws Exception {
        final Instant now = Instant.now();
        final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(userId.toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(expirationOffsetSeconds)))
                .claim("fid", UUID.randomUUID().toString())
                .claim("type", "refresh")
                .build();
        final JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(kid)
                .build();
        final SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(signer);
        return jwt.serialize();
    }

    @Nested
    @DisplayName("key rotation overlap window")
    class OverlapWindow {

        @Test
        @DisplayName("구 키(kid=old)로 서명된 Access Token이 overlap window 내 검증 통과한다")
        void validateAccess_withOldKid_passes() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            final String token = buildAccessToken(signerOld, KID_OLD, userId, ACCESS_TTL);

            // When
            final JwtClaims claims = newValidator().validateAccess(token);

            // Then
            assertThat(claims.sub()).isEqualTo(userId);
            assertThat(claims.kid()).isEqualTo(KID_OLD);
        }

        @Test
        @DisplayName("신 키(kid=new)로 서명된 Access Token이 검증 통과한다")
        void validateAccess_withNewKid_passes() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            final String token = buildAccessToken(signerNew, KID_NEW, userId, ACCESS_TTL);

            // When
            final JwtClaims claims = newValidator().validateAccess(token);

            // Then
            assertThat(claims.sub()).isEqualTo(userId);
            assertThat(claims.kid()).isEqualTo(KID_NEW);
        }

        @Test
        @DisplayName("구 키(kid=old)로 서명된 Refresh Token이 overlap window 내 검증 통과한다")
        void validateRefresh_withOldKid_passes() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            final String token = buildRefreshToken(signerOld, KID_OLD, userId, REFRESH_TTL);

            // When
            final RefreshClaims claims = newValidator().validateRefresh(token);

            // Then
            assertThat(claims.sub()).isEqualTo(userId);
        }
    }

    @Nested
    @DisplayName("알 수 없는 kid 처리")
    class UnknownKid {

        @Test
        @DisplayName("등록되지 않은 kid Access Token은 ACCESS_TOKEN_SIGNATURE 예외를 발생시킨다")
        void validateAccess_withUnknownKid_throwsSignatureError() throws Exception {
            // Given — kid=unknown 키로 서명
            final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            final KeyPair unknownPair = gen.generateKeyPair();
            final RSASSASigner unknownSigner = new RSASSASigner(unknownPair.getPrivate());
            final String token = buildAccessToken(unknownSigner, "unknown-kid", UUID.randomUUID(), ACCESS_TTL);

            // When & Then
            assertThatThrownBy(() -> newValidator().validateAccess(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.ACCESS_TOKEN_SIGNATURE);
                    });
        }

        @Test
        @DisplayName("등록되지 않은 kid Refresh Token은 REFRESH_TOKEN_SIGNATURE 예외를 발생시킨다")
        void validateRefresh_withUnknownKid_throwsSignatureError() throws Exception {
            // Given
            final KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            final KeyPair unknownPair = gen.generateKeyPair();
            final RSASSASigner unknownSigner = new RSASSASigner(unknownPair.getPrivate());
            final String token = buildRefreshToken(unknownSigner, "unknown-kid", UUID.randomUUID(), REFRESH_TTL);

            // When & Then
            assertThatThrownBy(() -> newValidator().validateRefresh(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_SIGNATURE);
                    });
        }
    }

    @Nested
    @DisplayName("만료 토큰 처리")
    class ExpiredToken {

        @Test
        @DisplayName("만료된 Access Token은 TOKEN_INVALID 예외를 발생시킨다")
        void validateAccess_withExpiredToken_throwsTokenInvalid() throws Exception {
            // Given
            final String token = buildAccessToken(signerNew, KID_NEW, UUID.randomUUID(), -1L);

            // When & Then
            assertThatThrownBy(() -> newValidator().validateAccess(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.TOKEN_INVALID);
                    });
        }

        @Test
        @DisplayName("만료된 Refresh Token은 REFRESH_TOKEN_EXPIRED 예외를 발생시킨다")
        void validateRefresh_withExpiredToken_throwsRefreshExpired() throws Exception {
            // Given
            final String token = buildRefreshToken(signerNew, KID_NEW, UUID.randomUUID(), -1L);

            // When & Then
            assertThatThrownBy(() -> newValidator().validateRefresh(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_EXPIRED);
                    });
        }
    }

    @Nested
    @DisplayName("서명 위변조 처리")
    class SignatureTampering {

        @Test
        @DisplayName("잘못된 키로 서명된 kid=new Access Token은 ACCESS_TOKEN_SIGNATURE 예외를 발생시킨다")
        void validateAccess_withWrongKeyForKid_throwsSignatureError() throws Exception {
            // Given — kid=new라고 헤더에 명시하지만 실제 서명은 old 키로
            final String token = buildAccessToken(signerOld, KID_NEW, UUID.randomUUID(), ACCESS_TTL);

            // When & Then
            assertThatThrownBy(() -> newValidator().validateAccess(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.ACCESS_TOKEN_SIGNATURE);
                    });
        }
    }

    @Nested
    @DisplayName("kid 헤더 누락 처리")
    class MissingKid {

        /** kid 없이 Access Token을 생성하는 헬퍼. */
        private String buildAccessTokenWithoutKid(final RSASSASigner signer,
                final UUID userId, final long expirationOffsetSeconds) throws Exception {
            final Instant now = Instant.now();
            final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject(userId.toString())
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(expirationOffsetSeconds)))
                    .claim("role", "USER")
                    .claim("accountState", "ACTIVE")
                    .build();
            // keyID를 설정하지 않으면 kid 헤더가 null
            final JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).build();
            final SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(signer);
            return jwt.serialize();
        }

        /** kid 없이 Refresh Token을 생성하는 헬퍼. */
        private String buildRefreshTokenWithoutKid(final RSASSASigner signer,
                final UUID userId, final long expirationOffsetSeconds) throws Exception {
            final Instant now = Instant.now();
            final JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject(userId.toString())
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plusSeconds(expirationOffsetSeconds)))
                    .claim("fid", UUID.randomUUID().toString())
                    .claim("type", "refresh")
                    .build();
            final JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).build();
            final SignedJWT jwt = new SignedJWT(header, claims);
            jwt.sign(signer);
            return jwt.serialize();
        }

        @Test
        @DisplayName("kid 헤더가 없는 Access Token은 ACCESS_TOKEN_SIGNATURE 예외를 발생시킨다")
        void validateAccess_withMissingKid_throwsSignatureError() throws Exception {
            // Given
            final String token = buildAccessTokenWithoutKid(signerNew, UUID.randomUUID(), ACCESS_TTL);

            // When & Then
            assertThatThrownBy(() -> newValidator().validateAccess(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.ACCESS_TOKEN_SIGNATURE);
                    });
        }

        @Test
        @DisplayName("kid 헤더가 없는 Refresh Token은 REFRESH_TOKEN_SIGNATURE 예외를 발생시킨다")
        void validateRefresh_withMissingKid_throwsSignatureError() throws Exception {
            // Given
            final String token = buildRefreshTokenWithoutKid(signerNew, UUID.randomUUID(), REFRESH_TTL);

            // When & Then
            assertThatThrownBy(() -> newValidator().validateRefresh(token))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_SIGNATURE);
                    });
        }
    }
}
