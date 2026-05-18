package kr.echoturtle.engagement.infrastructure.redis;

import com.redis.testcontainers.RedisContainer;
import kr.echoturtle.engagement.application.port.out.SseTicketStorePort;
import kr.echoturtle.engagement.application.port.out.SseTicketStorePort.TicketPayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.autoconfigure.data.redis.DataRedisTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link RedisSseTicketStore} Redis Testcontainer 통합 테스트.
 *
 * <p>실제 Redis (Testcontainer) 에 대해 SETEX / GETDEL 동작,
 * TTL 만료 시 소비 불가, 1회 소비 보장을 검증한다.</p>
 *
 * @since 2026-05
 */
@DataRedisTest
@Import({RedisSseTicketStore.class, RedisAutoConfiguration.class})
@Testcontainers
@Tag("integration")
@DisplayName("RedisSseTicketStore Redis Testcontainer 통합 테스트")
class RedisSseTicketStoreIT {

    @Container
    @SuppressWarnings("resource")
    static final RedisContainer REDIS = new RedisContainer(
            DockerImageName.parse("redis:7-alpine"))
            .withReuse(true);

    @DynamicPropertySource
    static void overrideRedisProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379).toString());
    }

    @Autowired
    private SseTicketStorePort ticketStore;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @AfterEach
    void cleanupKeys() {
        // sse:ticket:* 키 전체 삭제 (테스트 격리)
        final var keys = this.redisTemplate.keys("sse:ticket:*");
        if (keys != null && !keys.isEmpty()) {
            this.redisTemplate.delete(keys);
        }
    }

    // ─── Happy Path ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: issue/consume 정상 흐름")
    class HappyIssueConsume {

        @Test
        @DisplayName("issue() 로 발급한 ticket 을 consume() 하면 userId/raidId payload 를 반환한다")
        void issue_thenConsume_returnsPayload() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            // When
            final String ticket = ticketStore.issue(userId, raidId, Duration.ofSeconds(30));
            final Optional<TicketPayload> result = ticketStore.consume(ticket);

            // Then
            assertThat(result).isPresent();
            assertThat(result.get().userId()).isEqualTo(userId);
            assertThat(result.get().raidId()).isEqualTo(raidId);
        }

        @Test
        @DisplayName("consume() 후 동일 ticket 을 재소비하면 empty 를 반환한다 (1회 소비 보장)")
        void consume_twice_secondReturnsEmpty() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final String ticket = ticketStore.issue(userId, raidId, Duration.ofSeconds(30));

            // When
            ticketStore.consume(ticket); // 1차 소비
            final Optional<TicketPayload> second = ticketStore.consume(ticket); // 2차 소비 시도

            // Then
            assertThat(second).isEmpty();
        }

        @Test
        @DisplayName("issue() 는 매번 다른 ticket 문자열을 발급한다")
        void issue_multipleCallsReturnDistinctTickets() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            // When
            final String ticket1 = ticketStore.issue(userId, raidId, Duration.ofSeconds(30));
            final String ticket2 = ticketStore.issue(userId, raidId, Duration.ofSeconds(30));

            // Then
            assertThat(ticket1).isNotEqualTo(ticket2);
        }
    }

    // ─── Edge Case ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: TTL 만료 및 경계 케이스")
    class EdgeCases {

        @Test
        @DisplayName("TTL 1초로 발급 후 2초 대기 시 consume() 은 empty 를 반환한다 (만료)")
        void issue_withShortTtl_consumeAfterExpiryReturnsEmpty() throws InterruptedException {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final String ticket = ticketStore.issue(userId, raidId, Duration.ofSeconds(1));

            // When
            Thread.sleep(2000); // TTL 만료 대기
            final Optional<TicketPayload> result = ticketStore.consume(ticket);

            // Then
            assertThat(result).isEmpty();
        }
    }

    // ─── Negative Test ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 잘못된 ticket 입력")
    class NegativeInvalidTicket {

        @Test
        @DisplayName("존재하지 않는 ticket 으로 consume() 하면 empty 를 반환한다")
        void consume_nonExistentTicket_returnsEmpty() {
            // When
            final Optional<TicketPayload> result = ticketStore.consume(UUID.randomUUID().toString());

            // Then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("null ticket 으로 consume() 하면 empty 를 반환한다")
        void consume_nullTicket_returnsEmpty() {
            assertThat(ticketStore.consume(null)).isEmpty();
        }

        @Test
        @DisplayName("blank ticket 으로 consume() 하면 empty 를 반환한다")
        void consume_blankTicket_returnsEmpty() {
            assertThat(ticketStore.consume("   ")).isEmpty();
        }

        @Test
        @DisplayName("issue() 에 null userId 전달 시 IllegalArgumentException 을 던진다")
        void issue_nullUserId_throwsIllegalArgument() {
            assertThatThrownBy(() -> ticketStore.issue(null, UUID.randomUUID(), Duration.ofSeconds(10)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("issue() 에 null raidId 전달 시 IllegalArgumentException 을 던진다")
        void issue_nullRaidId_throwsIllegalArgument() {
            assertThatThrownBy(() -> ticketStore.issue(UUID.randomUUID(), null, Duration.ofSeconds(10)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
