package kr.echoturtle.monolithicapp.auth.infrastructure.persistence;

import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link RefreshTokenStore#rotate}의 Java 측 호출 contract를 검증하는 단위 테스트.
 *
 * <p>Lua 스크립트 자체의 동시성 stress 테스트는 후속 PR로 분리한다.
 * 본 테스트는 Mockito 기반으로 Redis 실행 없이 다음을 검증한다:</p>
 * <ul>
 *   <li>{@link StringRedisTemplate#execute} 에 전달되는 KEYS/ARGV 정합성</li>
 *   <li>Lua 반환 문자열 → {@link RotateResult} 매핑 정확성</li>
 *   <li>{@link RotateResult} enum이 4가지 값을 가짐</li>
 *   <li>알 수 없는 반환값에 대한 방어적 처리</li>
 * </ul>
 *
 * @since 2026-04-29
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RefreshTokenStore — rotate 호출 contract")
class RefreshTokenStoreTest {

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private JwtKeyProperties jwtKeyProperties;

    @Mock
    private SetOperations<String, String> setOperations;

    private RefreshTokenStore store;

    private UUID familyId;
    private UUID oldJti;
    private UUID newJti;
    private UUID userId;
    private Duration ttl;

    @BeforeEach
    void setUp() {
        this.store = new RefreshTokenStore(this.redis, this.jwtKeyProperties);
        this.store.initScripts();

        this.familyId = UUID.randomUUID();
        this.oldJti = UUID.randomUUID();
        this.newJti = UUID.randomUUID();
        this.userId = UUID.randomUUID();
        this.ttl = Duration.ofSeconds(86400);
    }

    // =========================================================================
    // revokeAllForUser 빈 snapshot 방어
    // =========================================================================

    @Nested
    @DisplayName("revokeAllForUser — 빈 snapshot")
    class RevokeAllForUserEmptySnapshot {

        @Test
        @DisplayName("인덱스 snapshot 이 비어 있으면 user index DEL 을 호출하지 않는다")
        void revokeAllForUser_doesNotDeleteUserIndex_whenSnapshotEmpty() {
            // Given
            given(redis.opsForSet()).willReturn(setOperations);
            given(setOperations.members("rt:user:" + userId)).willReturn(Set.of());

            // When
            store.revokeAllForUser(userId);

            // Then
            verify(redis, never()).delete("rt:user:" + userId);
        }
    }

    /**
     * {@code redis.execute(script, keys, args...)} stub 설정 헬퍼.
     */
    private void stubExecute(final String returnValue) {
        given(this.redis.execute(
                any(DefaultRedisScript.class),
                any(List.class),
                any(Object[].class)))
                .willReturn(returnValue);
    }

    // =========================================================================
    // 반환값 매핑 (Happy Path)
    // =========================================================================

    @Nested
    @DisplayName("Lua 반환 문자열 → RotateResult 매핑")
    class LuaResultMapping {

        @Test
        @DisplayName("Lua가 ROTATED를 반환하면 RotateResult.ROTATED를 반환한다")
        void rotate_returnsRotated_whenLuaReturnsRotated() {
            // Given
            stubExecute("ROTATED");

            // When
            final RotateResult result = store.rotate(familyId, oldJti, newJti, userId, ttl);

            // Then
            assertThat(result).isEqualTo(RotateResult.ROTATED);
        }

        @Test
        @DisplayName("Lua가 REUSE_DETECTED를 반환하면 RotateResult.REUSE_DETECTED를 반환한다")
        void rotate_returnsReuseDetected_whenLuaReturnsReuseDetected() {
            // Given
            stubExecute("REUSE_DETECTED");

            // When
            final RotateResult result = store.rotate(familyId, oldJti, newJti, userId, ttl);

            // Then
            assertThat(result).isEqualTo(RotateResult.REUSE_DETECTED);
        }

        @Test
        @DisplayName("Lua가 INVALID를 반환하면 RotateResult.INVALID를 반환한다")
        void rotate_returnsInvalid_whenLuaReturnsInvalid() {
            // Given
            stubExecute("INVALID");

            // When
            final RotateResult result = store.rotate(familyId, oldJti, newJti, userId, ttl);

            // Then
            assertThat(result).isEqualTo(RotateResult.INVALID);
        }

        @Test
        @DisplayName("Lua가 FAMILY_NOT_FOUND를 반환하면 RotateResult.FAMILY_NOT_FOUND를 반환한다")
        void rotate_returnsFamilyNotFound_whenLuaReturnsFamilyNotFound() {
            // Given
            stubExecute("FAMILY_NOT_FOUND");

            // When
            final RotateResult result = store.rotate(familyId, oldJti, newJti, userId, ttl);

            // Then
            assertThat(result).isEqualTo(RotateResult.FAMILY_NOT_FOUND);
        }
    }

    // =========================================================================
    // KEYS / ARGV 정합성 검증 (Edge Case)
    // =========================================================================

    @Nested
    @DisplayName("Redis execute 호출 인자 정합성")
    class ExecuteArgumentVerification {

        @Test
        @DisplayName("KEYS 인자가 [rt:family, rt:jti:old, rt:jti:new, rt:user, rt:family:user] 5개와 일치한다")
        void rotate_passesCorrectKeys() {
            // Given
            stubExecute("ROTATED");

            @SuppressWarnings("unchecked")
            final ArgumentCaptor<List<String>> keysCaptor = ArgumentCaptor.forClass(List.class);

            // When
            store.rotate(familyId, oldJti, newJti, userId, ttl);

            // Then
            verify(redis).execute(
                    any(DefaultRedisScript.class),
                    keysCaptor.capture(),
                    any(Object[].class));
            final List<String> capturedKeys = keysCaptor.getValue();
            assertThat(capturedKeys).containsExactly(
                    "rt:family:" + familyId,
                    "rt:jti:" + oldJti,
                    "rt:jti:" + newJti,
                    "rt:user:" + userId,
                    "rt:family:user:" + familyId
            );
        }

        @Test
        @DisplayName("ARGV 인자가 [oldJti, newJti, ttl, familyId] 4개와 일치한다")
        void rotate_passesCorrectArgv() {
            // Given
            stubExecute("ROTATED");

            final ArgumentCaptor<Object[]> argvCaptor = ArgumentCaptor.forClass(Object[].class);

            // When
            store.rotate(familyId, oldJti, newJti, userId, ttl);

            // Then
            verify(redis).execute(
                    any(DefaultRedisScript.class),
                    any(List.class),
                    argvCaptor.capture());
            final Object[] capturedArgv = argvCaptor.getValue();
            assertThat(capturedArgv).containsExactly(
                    oldJti.toString(),
                    newJti.toString(),
                    String.valueOf(ttl.toSeconds()),
                    familyId.toString()
            );
        }
    }

    // =========================================================================
    // enum 구조 검증 및 방어적 처리 (Negative / Edge)
    // =========================================================================

    @Nested
    @DisplayName("RotateResult enum 및 방어적 처리")
    class RotateResultEnumAndDefensive {

        @Test
        @DisplayName("RotateResult enum은 정확히 4개의 값을 가진다")
        void rotateResultEnum_hasFourValues() {
            assertThat(RotateResult.values()).hasSize(4);
            assertThat(RotateResult.values()).containsExactlyInAnyOrder(
                    RotateResult.ROTATED,
                    RotateResult.REUSE_DETECTED,
                    RotateResult.INVALID,
                    RotateResult.FAMILY_NOT_FOUND
            );
        }

        @Test
        @DisplayName("Lua가 알 수 없는 문자열을 반환하면 IllegalArgumentException이 전파된다")
        void rotate_throwsWhenLuaReturnsUnknownString() {
            // Given
            stubExecute("UNKNOWN_VALUE");

            // When / Then
            assertThatThrownBy(() -> store.rotate(familyId, oldJti, newJti, userId, ttl))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
