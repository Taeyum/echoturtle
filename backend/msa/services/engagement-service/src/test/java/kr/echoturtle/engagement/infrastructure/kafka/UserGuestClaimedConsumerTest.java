package kr.echoturtle.engagement.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import kr.echoturtle.engagement.infrastructure.persistence.GuestOwnershipMigrationService;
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
 * UserGuestClaimedConsumer 단위 테스트.
 *
 * @since 2026-05-19
 */
@DisplayName("UserGuestClaimedConsumer 단위 테스트")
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
        void 정상_이벤트_마이그레이션_서비스_호출() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();
            final UUID eventId = UUID.randomUUID();
            final String payload = buildPayload(eventId, userId, guestUserId);

            // when
            consumer.onUserGuestClaimed(payload, VALID_SOURCE, VALID_TYPE);

            // then
            verify(migrationService).migrate(eq(eventId), eq(userId), eq(guestUserId), any());
        }

        @Test
        @DisplayName("DataIntegrityViolationException (중복 이벤트) 발생 시 silent skip 한다")
        void 중복_이벤트_silent_skip() {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID guestUserId = UUID.randomUUID();
            final UUID eventId = UUID.randomUUID();
            final String payload = buildPayload(eventId, userId, guestUserId);
            doThrow(new DataIntegrityViolationException("PK 충돌"))
                    .when(migrationService).migrate(any(), any(), any(), any());

            // when / then — 예외가 전파되지 않아야 한다
            assertThatNoException()
                    .isThrownBy(() -> consumer.onUserGuestClaimed(payload, VALID_SOURCE, VALID_TYPE));
        }
    }

    // ─── Edge (30%) ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("ce_source 헤더가 null 이면 migrationService 를 호출하지 않는다")
        void ce_source_null_skip() {
            // given
            final String payload = buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            // when
            consumer.onUserGuestClaimed(payload, null, VALID_TYPE);

            // then
            verify(migrationService, never()).migrate(any(), any(), any(), any());
        }

        @Test
        @DisplayName("ce_type 헤더가 null 이면 migrationService 를 호출하지 않는다")
        void ce_type_null_skip() {
            // given
            final String payload = buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            // when
            consumer.onUserGuestClaimed(payload, VALID_SOURCE, null);

            // then
            verify(migrationService, never()).migrate(any(), any(), any(), any());
        }

        @Test
        @DisplayName("ce_source 가 다른 서비스이면 migrationService 를 호출하지 않는다")
        void foreign_ce_source_skip() {
            // given
            final String payload = buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            // when
            consumer.onUserGuestClaimed(payload, "/turtle/other-service", VALID_TYPE);

            // then
            verify(migrationService, never()).migrate(any(), any(), any(), any());
        }

        @Test
        @DisplayName("ce_type 이 알 수 없는 타입이면 migrationService 를 호출하지 않는다")
        void unknown_ce_type_skip() {
            // given
            final String payload = buildPayload(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            // when
            consumer.onUserGuestClaimed(payload, VALID_SOURCE, "turtle.other.event.v1");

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
            // given
            final String invalidPayload = "NOT-JSON";

            // when / then
            assertThatThrownBy(() ->
                    consumer.onUserGuestClaimed(invalidPayload, VALID_SOURCE, VALID_TYPE))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("envelope id 필드 누락 시 IllegalStateException 을 rethrow 한다")
        void envelope_id_누락_rethrow() {
            // given — id 필드 없는 봉투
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

            // when / then
            assertThatThrownBy(() ->
                    consumer.onUserGuestClaimed(noIdPayload, VALID_SOURCE, VALID_TYPE))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("id 필드 없음");
        }

        @Test
        @DisplayName("data 필드의 userId 역직렬화 실패 시 IllegalStateException 을 rethrow 한다")
        void data_역직렬화_실패_rethrow() {
            // given — userId 가 UUID 형식이 아닌 페이로드
            final String invalidDataPayload = """
                    {
                      "id": "%s",
                      "source": "/turtle/user-service",
                      "type": "turtle.user.guest.claimed.v1",
                      "data": {
                        "userId": "NOT-UUID",
                        "guestUserId": "%s",
                        "claimedAt": "2026-05-19T12:00:00Z"
                      }
                    }
                    """.formatted(UUID.randomUUID(), UUID.randomUUID());

            // when / then
            assertThatThrownBy(() ->
                    consumer.onUserGuestClaimed(invalidDataPayload, VALID_SOURCE, VALID_TYPE))
                    .isInstanceOf(IllegalStateException.class);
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
