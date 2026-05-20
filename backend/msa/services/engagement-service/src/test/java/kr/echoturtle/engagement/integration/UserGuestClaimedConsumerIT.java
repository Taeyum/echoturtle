package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.engagement.domain.ProcessedEventId;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.ProcessedEventIdRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import kr.echoturtle.engagement.infrastructure.persistence.UserBadgeRepository;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * UserGuestClaimedConsumer 통합 테스트.
 *
 * <p>실제 Kafka broker (Testcontainers) + PostgreSQL 환경에서
 * {@code turtle.user.guest.claimed.v1} 이벤트가 listener wiring 을 거쳐
 * engagement 스키마 테이블의 user_id 마이그레이션까지 완주하는지 검증한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-19
 */
@Tag("integration")
@DisplayName("UserGuestClaimedConsumer 통합 테스트")
class UserGuestClaimedConsumerIT extends EngagementIntegrationTestBase {

    private static final String VALID_SOURCE = "/turtle/user-service";
    private static final String VALID_TYPE = "turtle.user.guest.claimed.v1";

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ProcessedEventIdRepository processedEventIdRepository;

    @Autowired
    private EngagementParticipationRepository participationRepository;

    @Autowired
    private TurtleStatsRepository turtleStatsRepository;

    @Autowired
    private UserBadgeRepository userBadgeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanupMigrationData() {
        this.jdbcTemplate.execute("DELETE FROM engagement.processed_event_id");
        this.jdbcTemplate.execute("DELETE FROM engagement.user_badges");
        this.jdbcTemplate.execute("DELETE FROM engagement.engagement_participation");
        this.jdbcTemplate.execute("DELETE FROM engagement.turtle_stats");
    }

    // ─── Happy (40%) ──────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("정상 이벤트 수신 후 processed_event_id 테이블에 event_id 가 기록된다")
        void 정상_이벤트_processed_event_id_기록() throws Exception {
            // given
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();

            // when
            kafkaTemplate.send(buildRecord(eventId, userId, guestUserId)).get();

            // then
            await().atMost(Duration.ofSeconds(20))
                    .pollInterval(Duration.ofMillis(500))
                    .untilAsserted(() -> {
                        final boolean exists = processedEventIdRepository
                                .findById(eventId).isPresent();
                        assertThat(exists).isTrue();
                    });
        }

        @Test
        @DisplayName("게스트의 engagement_participation 이 userId 로 갱신된다")
        void 게스트_participation_userId_갱신() throws Exception {
            // given — guest 참여 행 삽입
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID participationId = UUID.randomUUID();
            jdbcTemplate.update("""
                    INSERT INTO engagement.raids
                    (id, raid_type, status, title, capacity, scheduled_at)
                    VALUES (?, 'CITIZEN', 'SCHEDULED', '테스트 레이드', 30, now() + interval '1 hour')
                    """, raidId);
            jdbcTemplate.update("""
                    INSERT INTO engagement.engagement_participation
                    (id, raid_id, user_id, actor_state_at_creation, status, applied_at, created_at, updated_at)
                    VALUES (?, ?, ?, 'GUEST', 'APPLIED', now(), now(), now())
                    """, participationId, raidId, guestUserId);

            // when
            kafkaTemplate.send(buildRecord(eventId, userId, guestUserId)).get();

            // then — user_id 가 userId 로 갱신되어야 한다
            await().atMost(Duration.ofSeconds(20))
                    .pollInterval(Duration.ofMillis(500))
                    .untilAsserted(() -> {
                        final boolean guestRowGone = !participationRepository
                                .findByRaidIdAndUserId(raidId, guestUserId).isPresent();
                        final boolean userRowExists = participationRepository
                                .findByRaidIdAndUserId(raidId, userId).isPresent();
                        assertThat(guestRowGone).isTrue();
                        assertThat(userRowExists).isTrue();
                    });
        }
    }

    // ─── Edge (30%) ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("동일 eventId 를 2번 발행해도 processed_event_id 는 1건만 존재한다 (멱등성)")
        void 동일_이벤트_멱등성() throws Exception {
            // given
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();

            // when — 동일 이벤트 2회 발행
            kafkaTemplate.send(buildRecord(eventId, userId, guestUserId)).get();
            await().atMost(Duration.ofSeconds(10))
                    .until(() -> processedEventIdRepository.findById(eventId).isPresent());
            kafkaTemplate.send(buildRecord(eventId, userId, guestUserId)).get();

            // then — 1건만 존재해야 한다
            await().atMost(Duration.ofSeconds(15))
                    .pollInterval(Duration.ofMillis(500))
                    .untilAsserted(() -> {
                        final long count = processedEventIdRepository.findAll().stream()
                                .filter(e -> e.getEventId().equals(eventId))
                                .count();
                        assertThat(count).isEqualTo(1);
                    });
        }

        @Test
        @DisplayName("userId 와 guestUserId 가 동일 raid_id 에 모두 참여한 경우 guest 행은 삭제된다")
        void UNIQUE_충돌_게스트_행_삭제() throws Exception {
            // given — registered 와 guest 가 동일 레이드에 모두 참여
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            jdbcTemplate.update("""
                    INSERT INTO engagement.raids
                    (id, raid_type, status, title, capacity, scheduled_at)
                    VALUES (?, 'CITIZEN', 'SCHEDULED', '테스트 레이드', 30, now() + interval '1 hour')
                    """, raidId);
            jdbcTemplate.update("""
                    INSERT INTO engagement.engagement_participation
                    (id, raid_id, user_id, actor_state_at_creation, status, applied_at, created_at, updated_at)
                    VALUES (?, ?, ?, 'REGISTERED', 'APPLIED', now(), now(), now())
                    """, UUID.randomUUID(), raidId, userId);
            jdbcTemplate.update("""
                    INSERT INTO engagement.engagement_participation
                    (id, raid_id, user_id, actor_state_at_creation, status, applied_at, created_at, updated_at)
                    VALUES (?, ?, ?, 'GUEST', 'APPLIED', now(), now(), now())
                    """, UUID.randomUUID(), raidId, guestUserId);

            // when
            kafkaTemplate.send(buildRecord(eventId, userId, guestUserId)).get();

            // then — registered 행 보존, guest 행 삭제
            await().atMost(Duration.ofSeconds(20))
                    .pollInterval(Duration.ofMillis(500))
                    .untilAsserted(() -> {
                        final boolean userRowExists = participationRepository
                                .findByRaidIdAndUserId(raidId, userId).isPresent();
                        final boolean guestRowGone = !participationRepository
                                .findByRaidIdAndUserId(raidId, guestUserId).isPresent();
                        assertThat(userRowExists).isTrue();
                        assertThat(guestRowGone).isTrue();
                    });
        }

        @Test
        @DisplayName("ce_source 가 다른 서비스이면 processed_event_id 기록 없이 skip 된다")
        void foreign_ce_source_skip() throws Exception {
            // given
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();
            final ProducerRecord<String, String> record = buildRecord(eventId, userId, guestUserId);
            record.headers().remove("ce_source");
            record.headers().add("ce_source",
                    "/turtle/unknown-service".getBytes(StandardCharsets.UTF_8));

            // when
            kafkaTemplate.send(record).get();

            // then — 5초 후에도 processed_event_id 기록 없어야 한다
            await().pollDelay(Duration.ofSeconds(3))
                    .atMost(Duration.ofSeconds(8))
                    .untilAsserted(() ->
                            assertThat(processedEventIdRepository.findById(eventId)).isEmpty());
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative")
    class Negative {

        @Test
        @DisplayName("ce_source 헤더 누락 이벤트는 binding exception 없이 skip 된다")
        void ce_source_헤더_누락_skip() throws Exception {
            // given — ce_source 헤더 없는 ProducerRecord
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();
            final ProducerRecord<String, String> record = new ProducerRecord<>(
                    TurtleTopics.USER_GUEST_CLAIMED_V1,
                    userId.toString(),
                    buildEnvelope(eventId, userId, guestUserId));
            record.headers().add("ce_type", VALID_TYPE.getBytes(StandardCharsets.UTF_8));
            // ce_source 헤더 부재

            // when
            kafkaTemplate.send(record).get();

            // then
            await().pollDelay(Duration.ofSeconds(3))
                    .atMost(Duration.ofSeconds(8))
                    .untilAsserted(() ->
                            assertThat(processedEventIdRepository.findById(eventId)).isEmpty());
        }

        @Test
        @DisplayName("guestUserId 에 해당하는 데이터가 없어도 예외 없이 처리 완료된다")
        void 대상_데이터_없음_정상_처리() throws Exception {
            // given — DB 에 guestUserId 관련 행 없음
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();

            // when
            kafkaTemplate.send(buildRecord(eventId, userId, guestUserId)).get();

            // then — processed_event_id 기록만 있으면 된다
            await().atMost(Duration.ofSeconds(20))
                    .pollInterval(Duration.ofMillis(500))
                    .untilAsserted(() ->
                            assertThat(processedEventIdRepository.findById(eventId)).isPresent());
        }
    }

    // ─── Helper ───────────────────────────────────────────────────────────────

    private ProducerRecord<String, String> buildRecord(
            final UUID eventId, final UUID userId, final UUID guestUserId) {
        final ProducerRecord<String, String> record = new ProducerRecord<>(
                TurtleTopics.USER_GUEST_CLAIMED_V1,
                userId.toString(),
                buildEnvelope(eventId, userId, guestUserId));
        record.headers().add("ce_source", VALID_SOURCE.getBytes(StandardCharsets.UTF_8));
        record.headers().add("ce_type", VALID_TYPE.getBytes(StandardCharsets.UTF_8));
        return record;
    }

    private String buildEnvelope(final UUID eventId, final UUID userId, final UUID guestUserId) {
        return """
                {
                  "id": "%s",
                  "source": "/turtle/user-service",
                  "specversion": "1.0",
                  "type": "turtle.user.guest.claimed.v1",
                  "data": {
                    "userId": "%s",
                    "guestUserId": "%s",
                    "claimedAt": "2026-05-19T12:00:00Z"
                  }
                }
                """.formatted(eventId, userId, guestUserId);
    }
}
