package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.api.dto.sse.SseTicketResponse;
import kr.echoturtle.engagement.application.port.out.SseTicketStorePort;
import kr.echoturtle.engagement.application.sse.SseMetrics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SseTicketService} 단위 테스트.
 *
 * <p>ticket 발급 정상 흐름, TTL 계산 정확성, null 파라미터 방어를 검증한다.</p>
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("SseTicketService 단위 테스트")
class SseTicketServiceTest {

    @Mock
    private SseTicketStorePort ticketStore;

    @Mock
    private SseMetrics sseMetrics;

    @Mock
    private Clock clock;

    @InjectMocks
    private SseTicketService sseTicketService;

    // ─── Happy Path ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: ticket 정상 발급")
    class HappyIssue {

        @Test
        @DisplayName("유효한 userId, raidId 로 issue() 호출 시 ticket 응답을 반환한다")
        void issue_validParams_returnsTicketResponse() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final String expectedTicket = UUID.randomUUID().toString();
            final Instant now = Instant.parse("2026-05-18T12:00:00Z");
            when(clock.instant()).thenReturn(now);
            when(ticketStore.issue(eq(userId), eq(raidId), eq(SseTicketService.TICKET_TTL)))
                    .thenReturn(expectedTicket);

            // When
            final SseTicketResponse response = sseTicketService.issue(userId, raidId);

            // Then
            assertThat(response.ticket()).isEqualTo(expectedTicket);
            assertThat(response.raidId()).isEqualTo(raidId);
            assertThat(response.ttlSeconds()).isEqualTo(10L);
            assertThat(response.expiresAt()).isEqualTo(now.plusSeconds(10));
        }

        @Test
        @DisplayName("issue() 호출 시 sseMetrics.incrementTicketsIssued() 가 정확히 1회 호출된다")
        void issue_callsMetricsIncrement() {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final Instant now = Instant.parse("2026-05-18T12:00:00Z");
            when(clock.instant()).thenReturn(now);
            when(ticketStore.issue(any(), any(), any())).thenReturn("some-ticket");

            // When
            sseTicketService.issue(userId, raidId);

            // Then
            verify(sseMetrics, times(1)).incrementTicketsIssued();
        }

        @Test
        @DisplayName("computeExpiresAt() 는 Clock 기반 현재 시각 + 10초를 반환한다")
        void computeExpiresAt_returnsNowPlusTtl() {
            // Given
            final Instant fixedNow = Instant.parse("2026-05-18T09:00:00Z");
            when(clock.instant()).thenReturn(fixedNow);

            // When
            final Instant expiresAt = sseTicketService.computeExpiresAt();

            // Then
            assertThat(expiresAt).isEqualTo(fixedNow.plusSeconds(10));
        }
    }

    // ─── Edge Case ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 파라미터 경계")
    class EdgeCases {

        @Test
        @DisplayName("TICKET_TTL 은 10초이다")
        void ticketTtl_is10Seconds() {
            assertThat(SseTicketService.TICKET_TTL.toSeconds()).isEqualTo(10L);
        }
    }

    // ─── Negative Test ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: null 파라미터 검증")
    class NegativeNullParams {

        @Test
        @DisplayName("userId 가 null 이면 IllegalArgumentException 을 던진다")
        void issue_nullUserId_throwsIllegalArgument() {
            assertThatThrownBy(() -> sseTicketService.issue(null, UUID.randomUUID()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("required");
        }

        @Test
        @DisplayName("raidId 가 null 이면 IllegalArgumentException 을 던진다")
        void issue_nullRaidId_throwsIllegalArgument() {
            assertThatThrownBy(() -> sseTicketService.issue(UUID.randomUUID(), null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("required");
        }

        @Test
        @DisplayName("userId, raidId 모두 null 이면 IllegalArgumentException 을 던진다")
        void issue_bothNull_throwsIllegalArgument() {
            assertThatThrownBy(() -> sseTicketService.issue(null, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
