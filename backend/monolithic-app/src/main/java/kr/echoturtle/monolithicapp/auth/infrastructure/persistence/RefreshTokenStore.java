package kr.echoturtle.monolithicapp.auth.infrastructure.persistence;

import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

/**
 * Refresh Token family를 Redis에 저장/관리하는 store.
 *
 * <p>Key 구조:</p>
 * <ul>
 *   <li>{@code rt:family:{familyId}} = active jti (string), TTL = refresh ttl</li>
 *   <li>{@code rt:jti:{jti}} = "VALID" / "USED" / "REVOKED", TTL = refresh ttl</li>
 * </ul>
 *
 * <p>Reuse Detection: {@link #rotate} 호출 시 기존 jti가 USED이면 family 전체 COMPROMISED로 판단한다.
 * 호출자가 {@link #invalidateFamily}를 수행하여 AUTH_009 응답을 처리한다.</p>
 *
 * <p>설계 근거: docs/03_security.md §2.2, API spec AUTH_009</p>
 *
 * @since 2026-04-23
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenStore {

    private final StringRedisTemplate redis;
    private final JwtKeyProperties jwtKeyProperties;

    /**
     * 신규 family를 생성하고 초기 jti를 등록한다.
     *
     * @param familyId family ID
     * @param jti      초기 JWT ID
     * @param userId   사용자 ID (audit 목적)
     * @param ttl      TTL
     */
    public void createFamily(final UUID familyId, final UUID jti, final UUID userId, final Duration ttl) {
        this.redis.opsForValue().set("rt:family:" + familyId, jti.toString(), ttl);
        this.redis.opsForValue().set("rt:jti:" + jti, "VALID", ttl);
    }

    /**
     * Refresh Token을 rotation한다.
     *
     * <p>oldJti가 family의 active와 일치하고 VALID 상태인 경우에만 newJti로 교체하며
     * oldJti를 USED로 처리한다. 그 외의 경우는 reuse 탐지로 false를 반환한다.</p>
     *
     * @param familyId family ID
     * @param oldJti   이전 JWT ID
     * @param newJti   신규 JWT ID
     * @param ttl      신규 TTL
     * @return true=정상 rotate, false=reuse 탐지 (호출자가 invalidateFamily 처리)
     */
    public boolean rotate(final UUID familyId, final UUID oldJti, final UUID newJti, final Duration ttl) {
        final String active = this.redis.opsForValue().get("rt:family:" + familyId);
        final String state = this.redis.opsForValue().get("rt:jti:" + oldJti);
        if (active == null || !active.equals(oldJti.toString()) || !"VALID".equals(state)) {
            return false;
        }
        this.redis.opsForValue().set("rt:family:" + familyId, newJti.toString(), ttl);
        this.redis.opsForValue().set("rt:jti:" + oldJti, "USED", ttl);
        this.redis.opsForValue().set("rt:jti:" + newJti, "VALID", ttl);
        return true;
    }

    /**
     * family 전체를 무효화한다 (reuse detection 또는 logout).
     *
     * @param familyId family ID
     */
    public void invalidateFamily(final UUID familyId) {
        final String active = this.redis.opsForValue().get("rt:family:" + familyId);
        if (active != null) {
            this.redis.opsForValue().set("rt:jti:" + active, "REVOKED",
                    Duration.ofSeconds(this.jwtKeyProperties.refreshTtlSeconds()));
        }
        this.redis.delete("rt:family:" + familyId);
    }

    /**
     * 단일 jti를 즉시 revoke한다 (로그아웃).
     *
     * @param jti JWT ID
     */
    public void revoke(final UUID jti) {
        this.redis.opsForValue().set("rt:jti:" + jti, "REVOKED",
                Duration.ofSeconds(this.jwtKeyProperties.refreshTtlSeconds()));
    }
}
