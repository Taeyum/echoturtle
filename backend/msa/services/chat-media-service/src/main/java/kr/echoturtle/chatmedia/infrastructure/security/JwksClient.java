package kr.echoturtle.chatmedia.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.MessagingException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * auth-service JWKS 엔드포인트에서 RSA 공개키를 fetch 하고 TTL 캐시로 관리한다.
 *
 * <p>캐시가 만료되면 다음 {@link #verifiers()} 호출 시 동기 재fetch 한다.
 * fetch 실패 시 <b>fail-closed</b> 정책을 적용하여 캐시된 키가 없으면 {@link MessagingException} 을 던진다.
 * expired 캐시를 best-effort 로 재사용하지 않는다 — 보안 원칙 우선.</p>
 *
 * <p>구현은 {@link HttpClient} 동기 호출 + 단순 in-memory volatile 캐시다.
 * 여러 스레드가 만료 직후 동시에 fetch 를 시도할 수 있으나 at-most-once broadcast 이므로 허용한다.
 * 중복 fetch 가 우려되면 호출자에서 추가 동기화를 적용할 것.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Component
public class JwksClient {

    private final JwksProperties properties;
    private final HttpClient httpClient;

    /** kid → RSASSAVerifier 캐시. volatile 으로 가시성 보장, 교체는 불변 Map 으로 원자적. */
    private volatile Map<String, RSASSAVerifier> cachedVerifiers = Collections.emptyMap();

    /** 캐시 만료 시각. */
    private volatile Instant cacheExpiresAt = Instant.EPOCH;

    /**
     * JwksClient 를 생성한다.
     *
     * <p>{@code @Autowired} 는 패키지 수준 테스트용 생성자가 함께 존재하는 다중 생성자 환경에서
     * Spring 이 어느 생성자를 사용할지 명확히 선택하도록 명시한다. 미명시 시 default 생성자를 찾고
     * 실패한다 ({@code NoSuchMethodException}).</p>
     *
     * @param properties JWKS 설정 프로퍼티 (URI / issuer / audience / cacheTtl)
     */
    @Autowired
    public JwksClient(final JwksProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties 는 null 일 수 없습니다");
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /**
     * 패키지 수준 테스트용 생성자. HttpClient 를 주입받아 mock 가능하다.
     *
     * @param properties JWKS 설정 프로퍼티
     * @param httpClient 테스트용 {@link HttpClient}
     */
    JwksClient(final JwksProperties properties, final HttpClient httpClient) {
        this.properties = Objects.requireNonNull(properties, "properties 는 null 일 수 없습니다");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient 는 null 일 수 없습니다");
    }

    /**
     * kid → {@link RSASSAVerifier} 맵을 반환한다.
     *
     * <p>캐시가 유효하면 캐시를 반환한다.
     * 캐시가 만료되었거나 비어 있으면 JWKS 엔드포인트에서 동기 fetch 를 수행한다.
     * fetch 실패 또는 파싱 오류 시 <b>fail-closed</b>: 캐시된 키가 없으면 {@link MessagingException} throw.</p>
     *
     * @return kid → RSASSAVerifier 불변 맵 (비어 있지 않음이 보장됨)
     * @throws MessagingException JWKS fetch 실패 + 캐시 없는 경우 (fail-closed)
     */
    public Map<String, RSASSAVerifier> verifiers() {
        if (Instant.now().isBefore(this.cacheExpiresAt)) {
            return this.cachedVerifiers;
        }

        log.debug("JWKS 캐시 만료 또는 초기화 — 재fetch: {}", this.properties.jwksUri());
        try {
            final Map<String, RSASSAVerifier> fresh = fetchAndBuild();
            this.cachedVerifiers = Collections.unmodifiableMap(fresh);
            this.cacheExpiresAt = Instant.now().plusSeconds(this.properties.cacheTtlSeconds());
            log.debug("JWKS fetch 성공 — kid 수={}, 만료={}", fresh.size(), this.cacheExpiresAt);
            return this.cachedVerifiers;
        } catch (final Exception e) {
            log.warn("JWKS fetch 실패 — uri={}, error={}", this.properties.jwksUri(), e.getMessage());
            if (this.cachedVerifiers.isEmpty()) {
                throw new MessagingException("JWKS fetch 실패: 캐시된 키 없음 (fail-closed)", e);
            }
            log.warn("JWKS fetch 실패이나 캐시된 키 사용 거부 (fail-closed 정책) — 캐시 수={}", this.cachedVerifiers.size());
            throw new MessagingException("JWKS fetch 실패: 캐시 재사용 불허 (fail-closed)", e);
        }
    }

    /**
     * JWKS 엔드포인트를 동기 호출하여 kid → RSASSAVerifier 맵을 빌드한다.
     *
     * @return 신규 kid → RSASSAVerifier 맵
     * @throws IOException      HTTP 통신 오류
     * @throws ParseException   JWKS JSON 파싱 오류
     * @throws JOSEException    RSA 공개키 변환 오류
     * @throws InterruptedException HTTP 요청 인터럽트
     */
    private Map<String, RSASSAVerifier> fetchAndBuild()
            throws IOException, ParseException, JOSEException, InterruptedException {
        final HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(this.properties.jwksUri()))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        final HttpResponse<String> response =
                this.httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("JWKS fetch HTTP " + response.statusCode());
        }

        final JWKSet jwkSet = JWKSet.parse(response.body());
        final Map<String, RSASSAVerifier> map = new HashMap<>();
        for (final var key : jwkSet.getKeys()) {
            if (key instanceof final RSAKey rsaKey) {
                map.put(rsaKey.getKeyID(), new RSASSAVerifier(rsaKey.toRSAPublicKey()));
            }
        }

        if (map.isEmpty()) {
            throw new IOException("JWKS 에 RSA 키가 없습니다");
        }

        return map;
    }
}
