package kr.echoturtle.monolithicapp.auth.infrastructure.persistence;

import kr.echoturtle.monolithicapp._support.RedisIntegrationSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * RefreshTokenStore 의 사용자 단위 폐기 (revokeAllForUser) 동작을 검증하는 통합 테스트.
 *
 * <p>Redis Testcontainers 환경에서 아래를 검증한다:</p>
 * <ol>
 *   <li>createFamily — rt:user:{userId} Set 인덱스 + rt:family:user:{familyId} reverse key 원자 등록</li>
 *   <li>revokeAllForUser — family 2개 모두 폐기 + user index Set 삭제</li>
 *   <li>invalidateFamily — user index 에서 해당 family 만 제거</li>
 *   <li>rotate REUSE_DETECTED — user index 와 reverse key cleanup 회귀</li>
 * </ol>
 *
 * @since 2026-04-30
 */
@DisplayName("RefreshTokenStore — 사용자 인덱스 통합 테스트")
class RefreshTokenStoreUserIndexIT extends RedisIntegrationSupport {

    @Autowired
    private RefreshTokenStore store;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @AfterEach
    void tearDown() {
        // 테스트 간 Redis 상태 격리 — 테스트 키 전부 삭제
        final Set<String> keys = this.redisTemplate.keys("rt:*");
        if (keys != null && !keys.isEmpty()) {
            this.redisTemplate.delete(keys);
        }
    }

    // =========================================================================
    // createFamily (Happy Path)
    // =========================================================================

    @Nested
    @DisplayName("createFamily — user index 등록")
    class CreateFamily {

        @Test
        @DisplayName("createFamily 가 rt:user:{userId} Set 에 familyId 를 등록한다")
        void createFamily_addsToUserIndex() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();

            // When
            store.createFamily(familyId, jti, userId, Duration.ofMinutes(5));

            // Then
            final Set<String> members = redisTemplate.opsForSet().members("rt:user:" + userId);
            assertThat(members).containsExactly(familyId.toString());
        }

        @Test
        @DisplayName("createFamily 가 rt:family:user:{familyId} reverse key 를 등록한다")
        void createFamily_registersReverseKey() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();

            // When
            store.createFamily(familyId, jti, userId, Duration.ofMinutes(5));

            // Then
            final String storedUserId = redisTemplate.opsForValue().get("rt:family:user:" + familyId);
            assertThat(storedUserId).isEqualTo(userId.toString());
        }

        @Test
        @DisplayName("같은 userId 로 2회 createFamily 하면 user index 에 2건이 등록된다")
        void createFamily_twiceSameUser_twoFamiliesInIndex() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID f1 = UUID.randomUUID();
            final UUID f2 = UUID.randomUUID();

            // When
            store.createFamily(f1, UUID.randomUUID(), userId, Duration.ofMinutes(5));
            store.createFamily(f2, UUID.randomUUID(), userId, Duration.ofMinutes(5));

            // Then
            final Set<String> members = redisTemplate.opsForSet().members("rt:user:" + userId);
            assertThat(members).containsExactlyInAnyOrder(f1.toString(), f2.toString());
        }
    }

    // =========================================================================
    // revokeAllForUser (Happy Path + Edge)
    // =========================================================================

    @Nested
    @DisplayName("revokeAllForUser — 전체 family 폐기")
    class RevokeAllForUser {

        @Test
        @DisplayName("revokeAllForUser 가 모든 family pointer + reverse key + user index 를 삭제한다")
        void revokeAllForUser_clearsEverything() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID f1 = UUID.randomUUID();
            final UUID f2 = UUID.randomUUID();
            store.createFamily(f1, UUID.randomUUID(), userId, Duration.ofMinutes(5));
            store.createFamily(f2, UUID.randomUUID(), userId, Duration.ofMinutes(5));

            // When
            store.revokeAllForUser(userId);

            // Then
            assertThat(redisTemplate.hasKey("rt:family:" + f1)).isFalse();
            assertThat(redisTemplate.hasKey("rt:family:" + f2)).isFalse();
            assertThat(redisTemplate.hasKey("rt:family:user:" + f1)).isFalse();
            assertThat(redisTemplate.hasKey("rt:family:user:" + f2)).isFalse();
            assertThat(redisTemplate.hasKey("rt:user:" + userId)).isFalse();
        }

        @Test
        @DisplayName("revokeAllForUser 가 active jti 를 REVOKED 상태로 전환한다")
        void revokeAllForUser_revokesActiveJtis() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            store.createFamily(familyId, jti, userId, Duration.ofMinutes(5));

            // When
            store.revokeAllForUser(userId);

            // Then
            final String jtiState = redisTemplate.opsForValue().get("rt:jti:" + jti);
            assertThat(jtiState).isEqualTo("REVOKED");
        }

        @Test
        @DisplayName("revokeAllForUser 가 인덱스가 없는 사용자에게 호출되어도 예외 없이 무해하다")
        void revokeAllForUser_noopWhenIndexAbsent() {
            // Given
            final UUID userId = UUID.randomUUID();

            // When / Then — no exception
            assertThatCode(() -> store.revokeAllForUser(userId))
                    .doesNotThrowAnyException();
        }
    }

    // =========================================================================
    // invalidateFamily (Edge Case)
    // =========================================================================

    @Nested
    @DisplayName("invalidateFamily — user index 에서 단일 family 제거")
    class InvalidateFamily {

        @Test
        @DisplayName("invalidateFamily 가 rt:user:{userId} 에서 해당 familyId 만 제거한다")
        void invalidateFamily_removesFamilyFromUserIndex() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            store.createFamily(familyId, UUID.randomUUID(), userId, Duration.ofMinutes(5));

            // When
            store.invalidateFamily(familyId);

            // Then
            final Set<String> members = redisTemplate.opsForSet().members("rt:user:" + userId);
            assertThat(members).doesNotContain(familyId.toString());
            assertThat(redisTemplate.hasKey("rt:family:user:" + familyId)).isFalse();
        }

        @Test
        @DisplayName("invalidateFamily 가 family pointer + active jti + reverse key + user index 를 함께 정리한다")
        void invalidateFamily_cleansFamilyStateAtomically() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            store.createFamily(familyId, jti, userId, Duration.ofMinutes(5));

            // When
            store.invalidateFamily(familyId);

            // Then
            assertThat(redisTemplate.hasKey("rt:family:" + familyId)).isFalse();
            assertThat(redisTemplate.opsForValue().get("rt:jti:" + jti)).isEqualTo("REVOKED");
            assertThat(redisTemplate.hasKey("rt:family:user:" + familyId)).isFalse();
            assertThat(redisTemplate.opsForSet().members("rt:user:" + userId))
                    .doesNotContain(familyId.toString());
        }

        @Test
        @DisplayName("invalidateFamily 는 family pointer 가 없어도 reverse key 와 user index 를 정리한다")
        void invalidateFamily_whenFamilyPointerMissing_cleansReverseIndex() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID jti = UUID.randomUUID();
            store.createFamily(familyId, jti, userId, Duration.ofMinutes(5));
            redisTemplate.delete("rt:family:" + familyId);

            // When
            store.invalidateFamily(familyId);

            // Then
            assertThat(redisTemplate.hasKey("rt:family:user:" + familyId)).isFalse();
            assertThat(redisTemplate.opsForSet().members("rt:user:" + userId))
                    .doesNotContain(familyId.toString());
        }

        @Test
        @DisplayName("invalidateFamily 는 이미 삭제된 family 에 재호출되어도 예외 없이 종료한다")
        void invalidateFamily_isIdempotent() {
            // Given
            final UUID familyId = UUID.randomUUID();

            // When & Then
            assertThatCode(() -> store.invalidateFamily(familyId))
                    .doesNotThrowAnyException();
            assertThatCode(() -> store.invalidateFamily(familyId))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("invalidateFamily 가 같은 userId 의 다른 family 에는 영향을 주지 않는다")
        void invalidateFamily_doesNotAffectOtherFamilies() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID f1 = UUID.randomUUID();
            final UUID f2 = UUID.randomUUID();
            store.createFamily(f1, UUID.randomUUID(), userId, Duration.ofMinutes(5));
            store.createFamily(f2, UUID.randomUUID(), userId, Duration.ofMinutes(5));

            // When
            store.invalidateFamily(f1);

            // Then — f2 는 유지된다
            final Set<String> members = redisTemplate.opsForSet().members("rt:user:" + userId);
            assertThat(members).containsExactly(f2.toString());
        }
    }

    @Test
    @DisplayName("revokeAllForUser 는 reverse key 와 family pointer 가 없는 stale index member 도 제거한다")
    void revokeAllForUser_removesStaleIndexMemberWithoutReverseKeyAndFamilyPointer() {
        // Given
        final UUID userId = UUID.randomUUID();
        final UUID staleFamilyId = UUID.randomUUID();
        redisTemplate.opsForSet().add("rt:user:" + userId, staleFamilyId.toString());

        // When
        store.revokeAllForUser(userId);

        // Then
        assertThat(redisTemplate.opsForSet().members("rt:user:" + userId))
                .doesNotContain(staleFamilyId.toString());
    }

    // =========================================================================
    // rotate ROTATED — user index / reverse key 유지 회귀 (Happy)
    // =========================================================================

    @Nested
    @DisplayName("rotate ROTATED — user index 정합성")
    class NormalRotation {

        @Test
        @DisplayName("정상 rotate 후 user index 와 reverse key 는 유지되고 active jti 만 교체된다")
        void rotate_keepsUserIndexAndReverseKey() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID oldJti = UUID.randomUUID();
            final UUID newJti = UUID.randomUUID();
            store.createFamily(familyId, oldJti, userId, Duration.ofMinutes(5));

            // When
            final RotateResult result = store.rotate(familyId, oldJti, newJti, userId, Duration.ofMinutes(5));

            // Then
            assertThat(result).isEqualTo(RotateResult.ROTATED);
            assertThat(redisTemplate.opsForValue().get("rt:family:" + familyId))
                    .isEqualTo(newJti.toString());
            assertThat(redisTemplate.opsForValue().get("rt:jti:" + oldJti))
                    .isEqualTo("USED");
            assertThat(redisTemplate.opsForValue().get("rt:jti:" + newJti))
                    .isEqualTo("VALID");
            assertThat(redisTemplate.opsForValue().get("rt:family:user:" + familyId))
                    .isEqualTo(userId.toString());
            assertThat(redisTemplate.opsForSet().members("rt:user:" + userId))
                    .containsExactly(familyId.toString());
        }
    }

    // =========================================================================
    // rotate REUSE_DETECTED — user index cleanup 회귀 (Negative)
    // =========================================================================

    @Nested
    @DisplayName("rotate REUSE_DETECTED — user index cleanup 회귀")
    class ReuseDetection {

        @Test
        @DisplayName("REUSE_DETECTED 가 user index 와 reverse key 를 함께 정리한다")
        void reuseDetection_removesUserIndexAndReverseKey() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID familyId = UUID.randomUUID();
            final UUID jti1 = UUID.randomUUID();
            final UUID jti2 = UUID.randomUUID();
            final UUID jti3 = UUID.randomUUID();
            store.createFamily(familyId, jti1, userId, Duration.ofMinutes(5));
            // 정상 rotate 1회 — jti1 이 USED 로 전환되고 jti2 가 active 가 된다
            assertThat(store.rotate(familyId, jti1, jti2, userId, Duration.ofMinutes(5)))
                    .isEqualTo(RotateResult.ROTATED);

            // When — jti1(USED) 재사용 → REUSE_DETECTED
            final RotateResult result = store.rotate(familyId, jti1, jti3, userId, Duration.ofMinutes(5));

            // Then
            assertThat(result).isEqualTo(RotateResult.REUSE_DETECTED);
            assertThat(redisTemplate.hasKey("rt:family:" + familyId)).isFalse();
            // jti1 은 REUSE_DETECTED 발생 직전 USED 상태였으므로 이후에도 USED 를 유지한다
            assertThat(redisTemplate.opsForValue().get("rt:jti:" + jti1)).isEqualTo("USED");
            assertThat(redisTemplate.opsForValue().get("rt:jti:" + jti2)).isEqualTo("REVOKED");
            final Set<String> userIndex = redisTemplate.opsForSet().members("rt:user:" + userId);
            assertThat(userIndex).doesNotContain(familyId.toString());
            assertThat(redisTemplate.hasKey("rt:family:user:" + familyId)).isFalse();
        }
    }
}
