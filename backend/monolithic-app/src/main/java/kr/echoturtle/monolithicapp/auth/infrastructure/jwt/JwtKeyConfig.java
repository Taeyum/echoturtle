package kr.echoturtle.monolithicapp.auth.infrastructure.jwt;

import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RSA 키 페어를 로드(또는 dev 자동 생성)하여 Nimbus JOSE+JWT 빈을 노출한다.
 *
 * <p>PEM 미설정 시 dev용 ephemeral RSA-2048 키를 자동 생성한다.
 * 프로덕션 환경에서는 반드시 {@code app.security.jwt.private-key-pem} 설정이 필요하다.</p>
 *
 * <p>설계 근거: docs/03_security.md §3.3</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(JwtKeyProperties.class)
@RequiredArgsConstructor
public class JwtKeyConfig {

    private final JwtKeyProperties props;

    /**
     * RSAKey 빈을 생성한다. PEM 미설정 시 ephemeral 키를 자동 생성한다.
     *
     * @return Nimbus RSAKey (공개키 + 개인키 포함)
     * @throws Exception 키 파싱 또는 생성 실패 시
     */
    @Bean
    public RSAKey rsaKey() throws Exception {
        final RSAPublicKey pub;
        final RSAPrivateKey priv;
        if (this.props.privateKeyPem() == null || this.props.privateKeyPem().isBlank()) {
            log.warn("[JWT] PEM 미설정 -> ephemeral RSA 키 자동 생성 (dev 전용)");
            final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            final KeyPair keyPair = generator.generateKeyPair();
            pub = (RSAPublicKey) keyPair.getPublic();
            priv = (RSAPrivateKey) keyPair.getPrivate();
        } else {
            pub = parsePublic(this.props.publicKeyPem());
            priv = parsePrivate(this.props.privateKeyPem());
        }
        return new RSAKey.Builder(pub)
                .privateKey(priv)
                .keyID(this.props.kid())
                .build();
    }

    /**
     * 공개키만 포함한 JWKSet 빈을 생성한다. JWKS 엔드포인트에서 노출된다.
     *
     * @param rsaKey RSAKey 빈
     * @return JWKSet (공개키만 포함)
     */
    @Bean
    public JWKSet jwkSet(final RSAKey rsaKey) {
        return new JWKSet(rsaKey.toPublicJWK());
    }

    /**
     * JWT 서명용 RSASSASigner 빈을 생성한다.
     *
     * @param rsaKey RSAKey 빈
     * @return RSASSASigner
     * @throws Exception 서명기 초기화 실패 시
     */
    @Bean
    public RSASSASigner rsaSigner(final RSAKey rsaKey) throws Exception {
        return new RSASSASigner(rsaKey);
    }

    /**
     * JWT 검증용 kid-verifier 맵 빈을 생성한다.
     *
     * <p>JWKS 엔드포인트에서 노출되는 모든 키에 대해 verifier를 구성하여
     * key rotation 시 구 키와 신 키 토큰을 overlap window 내에서 동시에 검증할 수 있다.</p>
     *
     * @param jwkSet JWKSet 빈 (공개키만 포함)
     * @return kid → RSASSAVerifier 맵 (불변)
     * @throws Exception 검증기 초기화 실패 시
     */
    @Bean
    public Map<String, RSASSAVerifier> rsaVerifiers(final JWKSet jwkSet) throws Exception {
        final Map<String, RSASSAVerifier> result = new LinkedHashMap<>();
        for (final JWK jwk : jwkSet.getKeys()) {
            final RSAKey rsaKey = (RSAKey) jwk;
            result.put(rsaKey.getKeyID(), new RSASSAVerifier(rsaKey.toRSAPublicKey()));
        }
        log.info("[JWT] RSASSAVerifier 등록 kid 목록: {}", result.keySet());
        return Map.copyOf(result);
    }

    private static RSAPublicKey parsePublic(final String pem) throws Exception {
        final byte[] der = Base64.getDecoder().decode(strip(pem));
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    private static RSAPrivateKey parsePrivate(final String pem) throws Exception {
        final byte[] der = Base64.getDecoder().decode(strip(pem));
        return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static String strip(final String pem) {
        return pem
                .replaceAll("-----BEGIN [A-Z ]+-----", "")
                .replaceAll("-----END [A-Z ]+-----", "")
                .replaceAll("[\\r\\n\\t ]+", "");
    }
}
