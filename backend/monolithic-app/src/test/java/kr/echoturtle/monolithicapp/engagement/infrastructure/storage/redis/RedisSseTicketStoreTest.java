package kr.echoturtle.monolithicapp.engagement.infrastructure.storage.redis;

import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort.TicketPayload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.redis.DataRedisTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * {@link RedisSseTicketStore} Redis 통합 테스트.
 *
 * <p>Testcontainers Redis 7-alpine을 사용하여 실제 Redis SETEX / GETDEL 동작을 검증한다.
 * Happy 40% / Edge 30% / Negative 30% 비율을 준수한다.</p>
 *
 * @since 2026-05
 */
@Testcontainers
@DataRedisTest
@Import(RedisSseTicketStore.class)
class RedisSseTicketStoreTest {

    /** {@link RedisSseTicketStore}의 key prefix와 동일한 상수. */
    private static final String TICKET_KEY_PREFIX = "sse:ticket:";

    @Container
    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    /**
     * Testcontainers가 할당한 Redis 접속 정보를 Spring 프로퍼티로 주입한다.
     *
     * @param registry DynamicPropertyRegistry — Spring Test 컨텍스트가 제공한다
     */
    @DynamicPropertySource
    static void overrideRedisProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    private RedisSseTicketStore store;

    @Autowired
    private StringRedisTemplate redisTemplate;

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 발급 및 소비")
    class HappyPath {

        @Test
        @DisplayName("발급 후 consume하면 올바른 userId와 raidId가 반환된다")
        void issueThenConsume_returnsCorrectPayload() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final String ticket = store.issue(userId, raidId, Duration.ofSeconds(10));
            final Optional<TicketPayload> payload = store.consume(ticket);

            assertThat(payload).isPresent();
            assertThat(payload.get().userId()).isEqualTo(userId);
            assertThat(payload.get().raidId()).isEqualTo(raidId);
        }

        @Test
        @DisplayName("발급된 ticket은 UUID 형식이다")
        void issue_returnsUuidFormatTicket() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final String ticket = store.issue(userId, raidId, Duration.ofSeconds(10));

            // UUID.fromString 성공 여부로 UUID 형식 검증
            assertThat(UUID.fromString(ticket)).isNotNull();
        }

        @Test
        @DisplayName("서로 다른 발급 요청은 서로 다른 ticket을 반환한다")
        void issue_returnsDifferentTickets() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final String ticket1 = store.issue(userId, raidId, Duration.ofSeconds(10));
            final String ticket2 = store.issue(userId, raidId, Duration.ofSeconds(10));

            assertThat(ticket1).isNotEqualTo(ticket2);
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("같은 ticket을 두 번 consume하면 두 번째는 empty를 반환한다")
        void doubleConsumeReturnsEmpty() {
            final String ticket = store.issue(UUID.randomUUID(), UUID.randomUUID(), Duration.ofSeconds(10));
            store.consume(ticket);

            assertThat(store.consume(ticket)).isEmpty();
        }

        @Test
        @DisplayName("TTL 만료 후 key가 Redis에서 삭제되고 consume은 empty를 반환한다")
        void expiredTicketReturnsEmpty() {
            final String ticket = store.issue(UUID.randomUUID(), UUID.randomUUID(), Duration.ofSeconds(1));

            // TTL 만료 여부를 hasKey()로 polling — consume()은 GETDEL이라 첫 polling에서 ticket을 소비하므로
            // 만료 자체는 Redis key 존재 여부로 검증하고, 만료 확정 후 마지막에 한 번만 consume() 호출한다.
            await().atMost(15, SECONDS).pollInterval(500, MILLISECONDS)
                    .until(() -> !Boolean.TRUE.equals(redisTemplate.hasKey(TICKET_KEY_PREFIX + ticket)));

            assertThat(store.consume(ticket)).isEmpty();
        }

        @Test
        @DisplayName("blank ticket 문자열은 empty를 반환한다")
        void blankTicketReturnsEmpty() {
            assertThat(store.consume("")).isEmpty();
            assertThat(store.consume("   ")).isEmpty();
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — 예외 경로")
    class NegativeTest {

        @Test
        @DisplayName("존재하지 않는 ticket은 empty를 반환한다")
        void invalidTicketReturnsEmpty() {
            assertThat(store.consume("not-a-valid-ticket-xyz")).isEmpty();
        }

        @Test
        @DisplayName("null ticket은 empty를 반환한다")
        void nullTicketReturnsEmpty() {
            assertThat(store.consume(null)).isEmpty();
        }

        @Test
        @DisplayName("raidId가 null인 발급은 IllegalArgumentException을 던진다")
        void issueRejectsNullRaidId() {
            assertThatThrownBy(() -> store.issue(UUID.randomUUID(), null, Duration.ofSeconds(10)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("userId가 null인 발급은 IllegalArgumentException을 던진다")
        void issueRejectsNullUserId() {
            assertThatThrownBy(() -> store.issue(null, UUID.randomUUID(), Duration.ofSeconds(10)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
