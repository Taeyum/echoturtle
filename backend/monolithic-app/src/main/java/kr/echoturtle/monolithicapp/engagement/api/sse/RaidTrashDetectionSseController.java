package kr.echoturtle.monolithicapp.engagement.api.sse;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.port.in.SubscribeRaidTrashStreamUseCase;
import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort;
import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort.TicketPayload;
import kr.echoturtle.monolithicapp.engagement.application.sse.metrics.SseMetrics;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

/**
 * 레이드 쓰레기 탐지 실시간 스트림 SSE 컨트롤러.
 *
 * <p>EventSource는 Authorization 헤더 전달이 불가하므로 query string의 1회용 ticket으로 인증한다.
 * ticket은 {@code /api/v1/sse/tickets}에서 발급받아야 하며, 연결 시 단 한 번 소비된다.
 * ticket 발급 단계에서 인증된 userId와 raidId를 ticket payload로부터 추출하여 UseCase에 전달한다.
 * 본 endpoint는 SecurityConfig에서 permitAll로 설정되며 Authorization 헤더 없이도 접근 가능하다.</p>
 *
 * @since 2026-05
 */
@RestController
@RequestMapping("/api/v1/raids")
@RequiredArgsConstructor
public class RaidTrashDetectionSseController {

    private final SseTicketStorePort ticketStore;
    private final SubscribeRaidTrashStreamUseCase subscribeUseCase;
    private final SseMetrics sseMetrics;

    /**
     * 레이드 쓰레기 탐지 실시간 스트림에 구독한다.
     *
     * <p>ticket을 소비하고 payload에서 userId와 raidId를 추출한다.
     * path의 raidId와 ticket payload의 raidId가 다르면 {@code INVALID_SSE_TICKET}으로 거부한다.
     * lastEventId는 query param과 Last-Event-ID 헤더를 모두 허용하며, query param이 우선한다.</p>
     *
     * @param raidId            구독 대상 레이드 ID
     * @param ticket            1회용 SSE ticket (query string, 필수)
     * @param lastEventId       재연결 시 마지막 수신 이벤트 ID (query param, 선택)
     * @param lastEventIdHeader 재연결 시 마지막 수신 이벤트 ID (Last-Event-ID 헤더, 선택)
     * @return X-Accel-Buffering: no 헤더가 포함된 SSE 이미터 ResponseEntity
     * @throws BusinessException ticket이 유효하지 않거나 만료·소비된 경우, 또는 raidId 불일치 시 (INVALID_SSE_TICKET)
     * @since 2026-05
     */
    @GetMapping(path = "/{raidId}/trash-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> subscribe(
            @PathVariable final UUID raidId,
            @RequestParam final String ticket,
            @RequestParam(required = false) final String lastEventId,
            @RequestHeader(name = "Last-Event-ID", required = false) final String lastEventIdHeader
    ) {
        final TicketPayload payload = this.ticketStore.consume(ticket)
                .orElseThrow(() -> new BusinessException(EngagementErrorCode.INVALID_SSE_TICKET));
        this.sseMetrics.incrementTicketsConsumed();

        if (!raidId.equals(payload.raidId())) {
            throw new BusinessException(EngagementErrorCode.INVALID_SSE_TICKET);
        }

        final String replayCursor = resolveLastEventId(lastEventId, lastEventIdHeader);
        final SseEmitter emitter = this.subscribeUseCase.subscribe(payload.userId(), raidId, replayCursor);

        return ResponseEntity.ok()
                .header("X-Accel-Buffering", "no")
                .body(emitter);
    }

    private static String resolveLastEventId(final String queryParam, final String header) {
        if (queryParam != null && !queryParam.isBlank()) {
            return queryParam;
        }
        if (header != null && !header.isBlank()) {
            return header;
        }
        return null;
    }
}
