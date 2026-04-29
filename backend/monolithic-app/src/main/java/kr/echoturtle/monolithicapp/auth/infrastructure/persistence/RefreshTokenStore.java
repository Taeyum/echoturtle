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
 * <p>Reuse Detection: {@link #rotate} 호출 시 oldJti가 USED 상태이면 탈취 의심으로 판단하여
 * Lua 스크립트 내에서 원자적으로 active jti REVOKED + family pointer 삭제를 처리한다.
 * 호출자는 {@link RotateResult#REUSE_DETECTED} 결과를 받아 AUTH_009 응답을 처리한다.</p>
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

    private DefaultRedisScript<String> rotateScript;

    /**
     * Lua 스크립트를 classpath에서 로드하여 캐시한다.
     */
    @PostConstruct
    void initRotateScript() {
        this.rotateScript = new DefaultRedisScript<>();
        this.rotateScript.setScriptSource(
                new ResourceScriptSource(new ClassPathResource("scripts/refresh-rotate.lua")));
        this.rotateScript.setResultType(String.class);
    }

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
     * Refresh Token을 Lua 스크립트 단일 호출로 원자적으로 rotation한다.
     *
     * <p>정상 회전 조건: oldJti 가 family의 active와 일치하고 VALID 상태인 경우에만 newJti로 교체한다.
     * 재사용 감지(USED 상태의 oldJti 접근) 시 Lua 내에서 active jti REVOKED와 family pointer 삭제까지
     * 원자적으로 수행하므로 호출자가 별도로 {@link #invalidateFamily}를 호출할 필요가 없다.</p>
     *
     * @param familyId family ID
     * @param oldJti   이전 JWT ID
     * @param newJti   신규 JWT ID
     * @param ttl      신규 TTL
     * @return rotation 결과 ({@link RotateResult})
     */
    public RotateResult rotate(final UUID familyId, final UUID oldJti, final UUID newJti, final Duration ttl) {
        final List<String> keys = List.of(
                "rt:family:" + familyId,
                "rt:jti:" + oldJti,
                "rt:jti:" + newJti
        );
        final String result = this.redis.execute(
                this.rotateScript, keys,
                oldJti.toString(), newJti.toString(), String.valueOf(ttl.toSeconds())
        );
        return RotateResult.valueOf(result);
    }

    /**
     * family 전체를 무효화한다 (logout 또는 외부에서 명시적 invalidation).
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
