package kr.echoturtle.monolithicapp.notification.integration;

import kr.echoturtle.monolithicapp._support.RedisIntegrationSupport;
import kr.echoturtle.monolithicapp.notification.application.exception.RateLimitedException;
import kr.echoturtle.monolithicapp.notification.application.port.RateLimiterPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * 일괄 읽음 처리 사용자 빈도 제한 통합 테스트.
 *
 * <p>Redis Testcontainer를 사용하여 token bucket 동작을 검증한다.
 * capacity 3 / window 5s 소규모 파라미터로 테스트 실행 시간을 최소화한다.</p>
 *
 * @since 2026-04-28
 */
class NotificationReadAllRateLimitTest extends RedisIntegrationSupport {

    @Autowired
    private RateLimiterPort rateLimiter;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private static final String ACTION = "read-all-test";
    private static final int CAPACITY = 3;
    private static final int WINDOW_SECONDS = 5;

    @AfterEach
    void cleanRedis() {
        // 테스트 간 Redis key 오염 방지
        final String pattern = "notif:" + ACTION + ":rate:*";
        final java.util.Set<String> keys = this.stringRedisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            this.stringRedisTemplate.delete(keys);
        }
    }

    @Nested
    @DisplayName("허용 범위 내 호출")
    class WithinLimit {

        @Test
        @DisplayName("capacity 이하 호출은 예외 없이 통과한다")
        void capacity_이하_호출은_통과한다() {
            // Given
            final UUID userId = UUID.randomUUID();

            // When & Then
            assertThatNoException().isThrownBy(() -> {
                for (int i = 0; i < CAPACITY; i++) {
                    rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS);
                }
            });
        }
    }

    @Nested
    @DisplayName("한도 초과")
    class OverLimit {

        @Test
        @DisplayName("capacity + 1번째 호출은 RateLimitedException을 던진다")
        void capacity_초과_호출은_예외를_던진다() {
            // Given
            final UUID userId = UUID.randomUUID();
            for (int i = 0; i < CAPACITY; i++) {
                rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS);
            }

            // When & Then
            assertThatThrownBy(() -> rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS))
                    .isInstanceOf(RateLimitedException.class)
                    .satisfies(ex -> {
                        final RateLimitedException rle = (RateLimitedException) ex;
                        assertThat(rle.getRetryAfterSeconds())
                                .as("retryAfterSeconds는 양수여야 한다")
                                .isPositive();
                    });
        }

        @Test
        @DisplayName("연속 초과 호출도 일관되게 예외를 던진다")
        void 연속_초과_호출도_예외를_던진다() {
            // Given
            final UUID userId = UUID.randomUUID();
            for (int i = 0; i < CAPACITY; i++) {
                rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS);
            }

            // When & Then
            for (int i = 0; i < 3; i++) {
                assertThatThrownBy(() -> rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS))
                        .isInstanceOf(RateLimitedException.class);
            }
        }
    }

    @Nested
    @DisplayName("사용자 격리")
    class UserIsolation {

        @Test
        @DisplayName("다른 사용자는 동일 액션에서 독립적인 limit을 갖는다")
        void 다른_사용자는_독립적인_limit을_갖는다() {
            // Given
            final UUID userA = UUID.randomUUID();
            final UUID userB = UUID.randomUUID();

            // userA가 한도 초과
            for (int i = 0; i < CAPACITY; i++) {
                rateLimiter.check(userA, ACTION, CAPACITY, WINDOW_SECONDS);
            }

            // When & Then — userB는 영향 없음
            assertThatNoException().isThrownBy(
                    () -> rateLimiter.check(userB, ACTION, CAPACITY, WINDOW_SECONDS));
        }
    }

    @Nested
    @DisplayName("윈도우 만료 후 재충전")
    class WindowExpiry {

        @Test
        @DisplayName("TTL 만료 후 동일 사용자가 다시 호출할 수 있다")
        void ttl_만료_후_재호출_가능하다() throws InterruptedException {
            // Given
            final UUID userId = UUID.randomUUID();
            // 한도 소진
            for (int i = 0; i < CAPACITY; i++) {
                rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS);
            }
            // 초과 확인
            assertThatThrownBy(() -> rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS))
                    .isInstanceOf(RateLimitedException.class);

            // When — TTL 만료 대기 (window + 1초 버퍼)
            Thread.sleep((WINDOW_SECONDS + 1) * 1000L);

            // Then — 재충전 후 통과
            assertThatNoException().isThrownBy(
                    () -> rateLimiter.check(userId, ACTION, CAPACITY, WINDOW_SECONDS));
        }
    }
}
