package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.application.port.in.IssueSseTicketUseCase;
import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort;
import kr.echoturtle.monolithicapp.engagement.application.sse.metrics.SseMetrics;
import kr.echoturtle.monolithicapp.engagement.dto.SseTicketResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * SSE ticket 발급 application service.
 *
 * <p>TTL은 10초 고정으로, 클라이언트가 SSE 연결 직전에 발급하여 즉시 사용하는 단기 ticket임을 가정한다.
 * ticket 검증 및 소비는 SSE 구독 진입점에서 {@link SseTicketStorePort}를 직접 호출한다.</p>
 *
 * @since 2026-05
 */
@Service
@RequiredArgsConstructor
public class SseTicketService implements IssueSseTicketUseCase {

    private static final Duration TICKET_TTL = Duration.ofSeconds(10);

    private final SseTicketStorePort ticketStore;
    private final Clock clock;
    private final SseMetrics sseMetrics;

    /**
     * 인증된 사용자에게 SSE 구독용 ticket을 발급한다.
     *
     * @param userId 인증 사용자 ID (null 불가)
     * @param raidId 구독 대상 raid ID (null 불가)
     * @return 발급된 ticket 문자열, raidId, 만료 시각, TTL 초를 포함하는 응답
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
     */
    @Override
    public SseTicketResponse issue(final UUID userId, final UUID raidId) {
        if (userId == null || raidId == null) {
            throw new IllegalArgumentException("userId and raidId are required for SSE ticket");
        }
        final String ticket = this.ticketStore.issue(userId, raidId, TICKET_TTL);
        this.sseMetrics.incrementTicketsIssued();
        return new SseTicketResponse(ticket, raidId, computeExpiresAt(), TICKET_TTL.toSeconds());
    }

    /**
     * 현재 시각에 TTL을 더한 만료 시각을 계산한다.
     *
     * @return 만료 시각 (현재 시각 + TICKET_TTL)
     */
    Instant computeExpiresAt() {
        return Instant.now(this.clock).plus(TICKET_TTL);
    }
}
