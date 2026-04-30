package kr.echoturtle.monolithicapp.auth.infrastructure.persistence;

import jakarta.annotation.PostConstruct;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Refresh Token family를 Redis에 저장/관리하는 store.
 *
 * <p>Key 구조:</p>
 * <ul>
 *   <li>{@code rt:family:{familyId}} = active jti (string), TTL = refresh ttl</li>
 *   <li>{@code rt:jti:{jti}} = "VALID" / "USED" / "REVOKED", TTL = refresh ttl</li>
 *   <li>{@code rt:user:{userId}} = Set&lt;familyId&gt;, TTL = max refresh ttl (사용자 단위 인덱스)</li>
 *   <li>{@code rt:family:user:{familyId}} = userId, TTL = refresh ttl (역참조 reverse key)</li>
 * </ul>
 *
 * <p>Reuse Detection: {@link #rotate} 호출 시 oldJti가 USED 상태이면 탈취 의심으로 판단하여
 * Lua 스크립트 내에서 원자적으로 active jti REVOKED + family pointer 삭제 +
 * user index SREM + reverse key DEL 을 처리한다.
 * 호출자는 {@link RotateResult#REUSE_DETECTED} 결과를 받아 AUTH_009 응답을 처리한다.</p>
 *
 * <p>설계 근거: docs/03_security.md §2.2, API spec AUTH_009</p>
 *
 * <p>주의: 단일 Redis 인스턴스 전제. Redis Cluster 환경에서는 Lua 스크립트의 hash slot 보장 불가.</p>
 *
 * @since 2026-04-23
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenStore {

    private final StringRedisTemplate redis;
    private final JwtKeyProperties jwtKeyProperties;

    private DefaultRedisScript<String> rotateScript;
    private DefaultRedisScript<String> createFamilyScript;

    /**
     * Lua 스크립트를 classpath에서 로드하여 캐시한다.
     */
    @PostConstruct
    void initScripts() {
        this.rotateScript = new DefaultRedisScript<>();
        this.rotateScript.setScriptSource(
                new ResourceScriptSource(new ClassPathResource("scripts/refresh-rotate.lua")));
        this.rotateScript.setResultType(String.class);

        this.createFamilyScript = new DefaultRedisScript<>();
        this.createFamilyScript.setScriptSource(
                new ResourceScriptSource(new ClassPathResource("scripts/refresh-create-family.lua")));
        this.createFamilyScript.setResultType(String.class);
    }

    /**
     * 신규 family를 생성하고 초기 jti 및 사용자 인덱스를 Lua 스크립트로 원자적으로 등록한다.
     *
     * <p>{@code rt:user:{userId}} Set 에 familyId 를 추가하고,
     * {@code rt:family:user:{familyId}} reverse key 를 함께 등록한다.
     * SADD 와 EXPIRE 를 분리하면 TTL race 가 발생하므로 반드시 Lua 로 원자화한다.</p>
     *
     * @param familyId family ID
     * @param jti      초기 JWT ID
     * @param userId   사용자 ID
     * @param ttl      TTL
     */
    public void createFamily(final UUID familyId, final UUID jti, final UUID userId, final Duration ttl) {
        final List<String> keys = List.of(
                "rt:family:" + familyId,
                "rt:jti:" + jti,
                "rt:user:" + userId,
                "rt:family:user:" + familyId
        );
        this.redis.execute(this.createFamilyScript, keys,
                familyId.toString(), jti.toString(), userId.toString(), String.valueOf(ttl.toSeconds()));
    }

    /**
     * Refresh Token을 Lua 스크립트 단일 호출로 원자적으로 rotation한다.
     *
     * <p>정상 회전 조건: oldJti 가 family의 active와 일치하고 VALID 상태인 경우에만 newJti로 교체한다.
     * 재사용 감지(USED 상태의 oldJti 접근) 시 Lua 내에서 active jti REVOKED, family pointer 삭제,
     * user index SREM, reverse key DEL 까지 원자적으로 수행하므로
     * 호출자가 별도로 {@link #invalidateFamily}를 호출할 필요가 없다.</p>
     *
     * @param familyId family ID
     * @param oldJti   이전 JWT ID
     * @param newJti   신규 JWT ID
     * @param userId   사용자 ID (user index cleanup 에 사용)
     * @param ttl      신규 TTL
     * @return rotation 결과 ({@link RotateResult})
     */
    public RotateResult rotate(final UUID familyId, final UUID oldJti, final UUID newJti,
                               final UUID userId, final Duration ttl) {
        final List<String> keys = List.of(
                "rt:family:" + familyId,
                "rt:jti:" + oldJti,
                "rt:jti:" + newJti,
                "rt:user:" + userId,
                "rt:family:user:" + familyId
        );
        final String result = this.redis.execute(
                this.rotateScript, keys,
                oldJti.toString(), newJti.toString(), String.valueOf(ttl.toSeconds()), familyId.toString()
        );
        return RotateResult.valueOf(result);
    }

    /**
     * family 전체를 무효화한다 (logout 또는 외부에서 명시적 invalidation).
     *
     * <p>reverse key 로 userId 를 찾아 {@code rt:user:{userId}} Set 에서 familyId 를 제거한다.</p>
     *
     * @param familyId family ID
     */
    public void invalidateFamily(final UUID familyId) {
        final String familyKey = "rt:family:" + familyId;
        final String reverseKey = "rt:family:user:" + familyId;
        final String active = this.redis.opsForValue().get(familyKey);
        final String userId = this.redis.opsForValue().get(reverseKey);
        if (active != null) {
            this.redis.opsForValue().set("rt:jti:" + active, "REVOKED",
                    Duration.ofSeconds(this.jwtKeyProperties.refreshTtlSeconds()));
        }
        this.redis.delete(familyKey);
        if (userId != null) {
            this.redis.opsForSet().remove("rt:user:" + userId, familyId.toString());
        }
        this.redis.delete(reverseKey);
    }

    /**
     * 사용자의 모든 Refresh Token family 를 폐기한다.
     *
     * <p>{@code rt:user:{userId}} Set 에서 SMEMBERS 로 family 목록을 조회하여
     * 각 family 에 {@link #invalidateFamily} 를 호출하고, 마지막으로 user index Set 을 삭제한다.</p>
     *
     * @param userId 폐기 대상 사용자 ID
     */
    public void revokeAllForUser(final UUID userId) {
        final String userIndexKey = "rt:user:" + userId;
        final Set<String> familyIds = this.redis.opsForSet().members(userIndexKey);
        if (familyIds == null || familyIds.isEmpty()) {
            this.redis.delete(userIndexKey);
            return;
        }
        for (final String familyId : familyIds) {
            try {
                this.invalidateFamily(UUID.fromString(familyId));
            } catch (final IllegalArgumentException e) {
                // stale 또는 손상된 familyId 는 Set 에서 직접 제거
                this.redis.opsForSet().remove(userIndexKey, familyId);
            }
        }
        this.redis.delete(userIndexKey);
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
