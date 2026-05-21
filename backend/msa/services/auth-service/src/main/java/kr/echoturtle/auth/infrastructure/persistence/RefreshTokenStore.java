package kr.echoturtle.auth.infrastructure.persistence;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import kr.echoturtle.auth.infrastructure.jwt.JwtKeyProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

/**
 * Refresh Token family 를 Redis 에 저장/관리하는 store.
 *
 * <p>Key 구조:</p>
 * <ul>
 *   <li>{@code rt:family:{familyId}} = active jti (string), TTL = refresh ttl</li>
 *   <li>{@code rt:jti:{jti}} = "VALID" / "USED" / "REVOKED", TTL = refresh ttl</li>
 *   <li>{@code rt:user:{userId}} = Set&lt;familyId&gt;, TTL = max refresh ttl (사용자 단위 인덱스)</li>
 *   <li>{@code rt:family:user:{familyId}} = userId, TTL = refresh ttl (역참조 reverse key)</li>
 * </ul>
 *
 * <p>Reuse Detection: {@link #rotate} 호출 시 oldJti 가 USED 상태이면 탈취 의심으로 판단하여
 * Lua 스크립트 내에서 원자적으로 active jti REVOKED + family pointer 삭제 +
 * user index SREM + reverse key DEL 을 처리한다.</p>
 *
 * <p>주의: 단일 Redis 인스턴스 전제. Redis Cluster 환경에서는 Lua 스크립트의 hash slot 보장 불가.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenStore {

    private final StringRedisTemplate redis;
    private final JwtKeyProperties jwtKeyProperties;

    private DefaultRedisScript<String> rotateScript;
    private DefaultRedisScript<String> createFamilyScript;
    private DefaultRedisScript<String> invalidateFamilyScript;

    /**
     * Lua 스크립트를 classpath 에서 로드하여 캐시한다.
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

        this.invalidateFamilyScript = new DefaultRedisScript<>();
        this.invalidateFamilyScript.setScriptSource(
                new ResourceScriptSource(new ClassPathResource("scripts/refresh-invalidate-family.lua")));
        this.invalidateFamilyScript.setResultType(String.class);
    }

    /**
     * 신규 family 를 생성하고 초기 jti 및 사용자 인덱스를 Lua 스크립트로 원자적으로 등록한다.
     *
     * @param familyId family ID
     * @param jti      초기 JWT ID
     * @param userId   사용자 ID
     * @param ttl      TTL
     */
    public void createFamily(
            final UUID familyId,
            final UUID jti,
            final UUID userId,
            final Duration ttl
    ) {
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
     * Refresh Token 을 Lua 스크립트 단일 호출로 원자적으로 rotation 한다.
     *
     * <p>재사용 감지(USED 상태의 oldJti 접근) 시 Lua 내에서 active jti REVOKED, family pointer 삭제,
     * user index SREM, reverse key DEL 까지 원자적으로 수행한다.</p>
     *
     * @param familyId family ID
     * @param oldJti   이전 JWT ID
     * @param newJti   신규 JWT ID
     * @param userId   사용자 ID (user index cleanup 에 사용)
     * @param ttl      신규 TTL
     * @return rotation 결과 ({@link RotateResult})
     */
    public RotateResult rotate(
            final UUID familyId,
            final UUID oldJti,
            final UUID newJti,
            final UUID userId,
            final Duration ttl
    ) {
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
     * family 전체를 Lua 스크립트 단일 호출로 원자적으로 무효화한다.
     *
     * @param familyId family ID
     */
    public void invalidateFamily(final UUID familyId) {
        final List<String> keys = List.of(
                "rt:family:" + familyId,
                "rt:family:user:" + familyId
        );
        final String result = this.redis.execute(
                this.invalidateFamilyScript,
                keys,
                familyId.toString(),
                String.valueOf(this.jwtKeyProperties.refreshTtlSeconds())
        );
        if (log.isDebugEnabled()) {
            log.debug("Refresh token family invalidation result={}, familyId={}", result, familyId);
        }
    }

    /**
     * 사용자의 모든 Refresh Token family 를 폐기한다.
     *
     * @param userId 폐기 대상 사용자 ID
     */
    public void revokeAllForUser(final UUID userId) {
        final String userIndexKey = "rt:user:" + userId;
        final Set<String> familyIds = this.redis.opsForSet().members(userIndexKey);
        if (familyIds == null || familyIds.isEmpty()) {
            return;
        }
        for (final String familyId : familyIds) {
            try {
                this.invalidateFamily(UUID.fromString(familyId));
                this.redis.opsForSet().remove(userIndexKey, familyId);
            } catch (final IllegalArgumentException e) {
                this.redis.opsForSet().remove(userIndexKey, familyId);
            }
        }
    }

    /**
     * 단일 jti 를 즉시 revoke 한다 (로그아웃).
     *
     * @param jti JWT ID
     */
    public void revoke(final UUID jti) {
        this.redis.opsForValue().set(
                "rt:jti:" + jti,
                "REVOKED",
                Duration.ofSeconds(this.jwtKeyProperties.refreshTtlSeconds())
        );
    }
}
