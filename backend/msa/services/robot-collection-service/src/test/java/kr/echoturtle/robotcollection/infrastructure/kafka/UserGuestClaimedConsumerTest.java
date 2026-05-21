package kr.echoturtle.robotcollection.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.robotcollection.application.GuestOwnershipMigrationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * UserGuestClaimedConsumer 단위 테스트 (robot-collection-service).
 *
 * @since 2026-05-19
 */
@DisplayName("UserGuestClaimedConsumer 단위 테스트 (robot-collection)")
class UserGuestClaimedConsumerTest {

    private static final String VALID_SOURCE = "/turtle/user-service";
    private static final String VALID_TYPE = "turtle.user.guest.claimed.v1";

    private final GuestOwnershipMigrationService migrationService =
            mock(GuestOwnershipMigrationService.class);
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final UserGuestClaimedConsumer consumer =
            new UserGuestClaimedConsumer(this.migrationService, this.objectMapper);

    // ─── Happy (40%) ──────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("정상 이벤트 수신 시 migrationService.migrate 를 호출한다")
        void 정상_이벤트_마이그레이션_호출() {
            // given
            final UUID eventId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();

            // when
            consumer.onUserGuestClaimed(buildPayload(eventId, userId, guestUserId), VALID_SOURCE, VALID_TYPE);

            // then
            verify(migrationService).migrate(eq(eventId), eq(userId), eq(guestUserId), any());
        }

        @Test
        @DisplayName("DataIntegrityViolationException (중복 이벤트) 발생 시 silent skip 한다")
        void 중복_이벤트_silent_skip() {
            // given
            doThrow(new DataIntegrityViolationException("PK 충돌"))
                    .when(migrationService).migrate(any(), any(), any(), any());

            // when / then
            assertThatNoException()
                    .isThrownBy(() -> consumer.onUserGuestClaimed(
                            buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                            VALID_SOURCE, VALID_TYPE));
        }
    }

    // ─── Edge (30%) ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("ce_source 헤더가 null 이면 migrationService 를 호출하지 않는다")
        void ce_source_null_skip() {
            // when
            consumer.onUserGuestClaimed(
                    buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                    null, VALID_TYPE);

            // then
            verify(migrationService, never()).migrate(any(), any(), any(), any());
        }

        @Test
        @DisplayName("foreign ce_source 이면 migrationService 를 호출하지 않는다")
        void foreign_ce_source_skip() {
            // when
            consumer.onUserGuestClaimed(
                    buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                    "/turtle/other-service", VALID_TYPE);

            // then
            verify(migrationService, never()).migrate(any(), any(), any(), any());
        }

        @Test
        @DisplayName("알 수 없는 ce_type 이면 migrationService 를 호출하지 않는다")
        void unknown_ce_type_skip() {
            // when
            consumer.onUserGuestClaimed(
                    buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                    VALID_SOURCE, "turtle.other.event.v1");

            // then
            verify(migrationService, never()).migrate(any(), any(), any(), any());
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative")
    class Negative {

        @Test
        @DisplayName("payload JSON 파싱 실패 시 IllegalStateException 을 rethrow 한다")
        void payload_파싱_실패_rethrow() {
            assertThatThrownBy(() ->
                    consumer.onUserGuestClaimed("NOT-JSON", VALID_SOURCE, VALID_TYPE))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("envelope id 필드 누락 시 IllegalStateException 을 rethrow 한다")
        void envelope_id_누락_rethrow() {
            // given
            final String noIdPayload = """
                    {
                      "source": "/turtle/user-service",
                      "type": "turtle.user.guest.claimed.v1",
                      "data": {
                        "userId": "%s",
                        "guestUserId": "%s",
                        "claimedAt": "2026-05-19T12:00:00Z"
                      }
                    }
                    """.formatted(UUID.randomUUID(), UUID.randomUUID());

            assertThatThrownBy(() ->
                    consumer.onUserGuestClaimed(noIdPayload, VALID_SOURCE, VALID_TYPE))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("id 필드 없음");
        }

        @Test
        @DisplayName("ce_type 헤더 null 이면 migrationService 를 호출하지 않는다")
        void ce_type_null_skip() {
            // when
            consumer.onUserGuestClaimed(
                    buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                    VALID_SOURCE, null);

            // then
            verify(migrationService, never()).migrate(any(), any(), any(), any());
        }
    }

    // ─── Helper ───────────────────────────────────────────────────────────────

    private String buildPayload(final UUID eventId, final UUID userId, final UUID guestUserId) {
        return """
                {
                  "id": "%s",
                  "source": "/turtle/user-service",
                  "type": "turtle.user.guest.claimed.v1",
                  "specversion": "1.0",
                  "data": {
                    "userId": "%s",
                    "guestUserId": "%s",
                    "claimedAt": "2026-05-19T12:00:00Z"
                  }
                }
                """.formatted(eventId, userId, guestUserId);
    }
}
