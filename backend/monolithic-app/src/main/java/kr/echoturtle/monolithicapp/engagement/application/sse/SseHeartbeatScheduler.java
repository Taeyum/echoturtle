package kr.echoturtle.monolithicapp.engagement.application.sse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * 활성 SSE 연결의 idle timeout을 방지하는 heartbeat 스케줄러.
 *
 * <p>25초마다 {@link EmitterRegistry}에 등록된 모든 연결에 ping 이벤트를 fan-out한다.
 * TCP 또는 L7 프록시의 idle timeout(대부분 30~60초)으로 연결이 끊기는 것을 예방한다.</p>
 *
 * <p><b>ping event id 미설정 정책</b>: {@link SseEmitter.SseEventBuilder#id(String)} 를 호출하지 않는다.
 * Last-Event-ID 헤더가 ping id로 오염되면 클라이언트 재연결 시 replay cursor가 잘못되는
 * Anti-pattern(ADR §SSE event schema)을 방지하기 위함이다.</p>
 *
 * <p>전송 실패(IOException / IllegalStateException) 연결은 즉시
 * {@link EmitterRegistry#deregister(UUID, UUID)}를 호출하여 정리한다.
 * 개별 연결 실패가 나머지 연결의 ping 전송을 중단시키지 않는다.</p>
 *
 * <p>{@code @Scheduled(fixedDelay = 25_000L)}의 fixedDelay는 "이전 실행 완료 후 25초"를
 * 의미하므로 활성 연결이 많을수록 누적 지연이 발생할 수 있다.
 * {@link SseConnection#send}의 {@link java.util.concurrent.locks.ReentrantLock}이
 * publisher의 trash-detected 이벤트와 ping 전송을 직렬화하므로 별도 락은 불필요하다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SseHeartbeatScheduler {

    private static final String PING_EVENT_NAME = "ping";

    private final EmitterRegistry registry;

    /**
     * 25초 간격으로 모든 활성 SSE 연결에 ping 이벤트를 송신한다.
     *
     * <p>활성 연결이 없으면 즉시 반환한다.
     * 각 레이드 ID를 순회하며 연결별로 {@link #ping(UUID, UUID, SseConnection)}을 호출한다.</p>
     *
     * @since 2026-05
     */
    @Scheduled(fixedDelay = 25_000L)
    public void sendHeartbeat() {
        if (this.registry.openConnectionCount() == 0) {
            return;
        }
        this.registry.getAllRaidIds().forEach(raidId -> {
            final Map<UUID, SseConnection> connections = this.registry.getByRaidId(raidId);
            connections.forEach((connectionId, connection) ->
                    this.ping(raidId, connectionId, connection));
        });
    }

    /**
     * 단일 SSE 연결에 ping 이벤트를 전송한다.
     *
     * <p>전송 성공 시 아무 부수효과도 없다.
     * IOException 또는 IllegalStateException 발생 시 해당 연결을 레지스트리에서 즉시 제거한다.
     * ping event에 {@code id}를 설정하지 않음으로써 Last-Event-ID 오염을 방지한다.</p>
     *
     * @param raidId       연결이 속한 레이드 ID
     * @param connectionId 연결 고유 ID
     * @param connection   ping을 보낼 SSE 연결
     * @since 2026-05
     */
    private void ping(final UUID raidId, final UUID connectionId, final SseConnection connection) {
        try {
            // ping event에 id 설정 금지 — Last-Event-ID 오염 방지 (ADR Anti-pattern)
            connection.send(SseEmitter.event()
                    .name(PING_EVENT_NAME)
                    .comment("keepalive")
                    .data("-"));
        } catch (final IOException | IllegalStateException e) {
            log.debug("SSE ping 실패 — 제거: raidId={} connectionId={} msg={}",
                    raidId, connectionId, e.getMessage());
            this.registry.deregister(raidId, connectionId);
        }
    }
}
