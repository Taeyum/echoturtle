package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort;
import kr.echoturtle.monolithicapp.engagement.application.sse.metrics.SseMetrics;
import kr.echoturtle.monolithicapp.engagement.dto.SseTicketResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * {@link SseTicketService} 단위 테스트.
 *
 * <p>{@link SseTicketStorePort}를 Mock으로 대체하고 {@link Clock}을 고정하여
 * service 계층의 contract만 검증한다.
 * Happy 40% / Edge 30% / Negative 30% 비율을 준수한다.</p>
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("SseTicketService 단위 테스트")
class SseTicketServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-05-01T12:00:00Z");

    @Mock
    private SseTicketStorePort ticketStore;

    @Mock
    private SseMetrics sseMetrics;

    private Clock fixedClock;
    private SseTicketService service;

    @BeforeEach
    void setUp() {
        this.fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        this.service = new SseTicketService(this.ticketStore, this.fixedClock, this.sseMetrics);
    }

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 발급")
    class HappyPath {

        @Test
        @DisplayName("store가 반환한 ticket 문자열을 그대로 응답에 포함한다")
        void issue_returnsTicketFromStore() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(eq(userId), eq(raidId), eq(Duration.ofSeconds(10))))
                    .thenReturn("ticket-x");

            final SseTicketResponse result = service.issue(userId, raidId);

            assertThat(result.ticket()).isEqualTo("ticket-x");
            verify(sseMetrics).incrementTicketsIssued();
        }

        @Test
        @DisplayName("TTL 10초가 store.issue에 전달된다")
        void issue_passesTtl10sToStore() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(any(), any(), any())).thenReturn("ticket-y");

            service.issue(userId, raidId);

            verify(ticketStore).issue(userId, raidId, Duration.ofSeconds(10));
        }

        @Test
        @DisplayName("expiresAt은 고정 Clock 기준 정확히 TTL 10초 후다")
        void issue_expiresAtIsExactlyNowPlusTtl() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(any(), any(), any())).thenReturn("ticket-z");

            final SseTicketResponse result = service.issue(userId, raidId);

            assertThat(result.expiresAt()).isEqualTo(FIXED_NOW.plus(Duration.ofSeconds(10)));
        }

        @Test
        @DisplayName("expiresAt은 현재 시각 이후이다")
        void issue_expiresAtIsAfterNow() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(any(), any(), any())).thenReturn("ticket-w");

            final SseTicketResponse result = service.issue(userId, raidId);

            assertThat(result.expiresAt()).isAfter(FIXED_NOW);
        }

        @Test
        @DisplayName("응답에 요청 raidId가 그대로 포함된다")
        void issue_returnsRaidIdInResponse() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(any(), any(), any())).thenReturn("ticket-r");

            final SseTicketResponse result = service.issue(userId, raidId);

            assertThat(result.raidId()).isEqualTo(raidId);
        }

        @Test
        @DisplayName("ttlSeconds는 10이다")
        void issue_returnsTtlSeconds10() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(any(), any(), any())).thenReturn("ticket-t");

            final SseTicketResponse result = service.issue(userId, raidId);

            assertThat(result.ttlSeconds()).isEqualTo(10L);
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("store가 UUID 형식 ticket을 반환하면 그대로 전달된다")
        void issue_uuidFormatTicketPassedThrough() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final String uuidTicket = UUID.randomUUID().toString();
            when(ticketStore.issue(any(), any(), any())).thenReturn(uuidTicket);

            final SseTicketResponse result = service.issue(userId, raidId);

            assertThat(result.ticket()).isEqualTo(uuidTicket);
        }

        @Test
        @DisplayName("computeExpiresAt은 고정 Clock 기준으로 TTL을 계산한다")
        void computeExpiresAt_returnsFixedNowPlusTtl() {
            final Instant expiresAt = service.computeExpiresAt();

            assertThat(expiresAt).isEqualTo(FIXED_NOW.plus(Duration.ofSeconds(10)));
        }

        @Test
        @DisplayName("서로 다른 userId에 대해 각각 독립적으로 store를 호출한다")
        void issue_differentUserIdCallsStoreIndependently() {
            final UUID userId1 = UUID.randomUUID();
            final UUID userId2 = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(eq(userId1), any(), any())).thenReturn("ticket-1");
            when(ticketStore.issue(eq(userId2), any(), any())).thenReturn("ticket-2");

            final SseTicketResponse r1 = service.issue(userId1, raidId);
            final SseTicketResponse r2 = service.issue(userId2, raidId);

            assertThat(r1.ticket()).isEqualTo("ticket-1");
            assertThat(r2.ticket()).isEqualTo("ticket-2");
        }

        @Test
        @DisplayName("서로 다른 raidId로 발급하면 각 응답의 raidId가 요청 raidId와 일치한다")
        void issue_differentRaidIdReflectedInResponse() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId1 = UUID.randomUUID();
            final UUID raidId2 = UUID.randomUUID();
            when(ticketStore.issue(any(), eq(raidId1), any())).thenReturn("ticket-a");
            when(ticketStore.issue(any(), eq(raidId2), any())).thenReturn("ticket-b");

            final SseTicketResponse r1 = service.issue(userId, raidId1);
            final SseTicketResponse r2 = service.issue(userId, raidId2);

            assertThat(r1.raidId()).isEqualTo(raidId1);
            assertThat(r2.raidId()).isEqualTo(raidId2);
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — 예외 경로")
    class NegativeTest {

        @Test
        @DisplayName("userId가 null이면 IllegalArgumentException을 던진다")
        void issue_rejectsNullUserId() {
            final UUID raidId = UUID.randomUUID();

            assertThatThrownBy(() -> service.issue(null, raidId))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("raidId가 null이면 IllegalArgumentException을 던진다")
        void issue_rejectsNullRaidId() {
            final UUID userId = UUID.randomUUID();

            assertThatThrownBy(() -> service.issue(userId, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("store에서 예외가 발생하면 상위로 전파된다")
        void issue_propagatesStoreException() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.issue(any(), any(), any())).thenThrow(new RuntimeException("redis down"));

            assertThatThrownBy(() -> service.issue(userId, raidId))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("redis down");
            verify(sseMetrics, never()).incrementTicketsIssued();
        }
    }
}
