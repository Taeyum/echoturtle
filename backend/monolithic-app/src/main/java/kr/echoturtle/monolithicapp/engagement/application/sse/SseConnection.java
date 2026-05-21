package kr.echoturtle.monolithicapp.engagement.application.sse;

import lombok.Getter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 단일 SSE 연결 정보와 전송 동기화 상태를 담는 Value Object.
 *
 * <p>{@link EmitterRegistry}의 내부 저장 단위로 사용된다.
 * connectionId는 동일 raidId 내 다중 연결을 구분하며,
 * userId는 연결 소유자를 식별한다.</p>
 *
 * <p>{@link #send(SseEmitter.SseEventBuilder)} 메서드는 {@link ReentrantLock}으로
 * 동시 전송을 직렬화하여 하나의 연결에 동시에 여러 이벤트가 전송되는 경우에도
 * 스트림 interleaving이 발생하지 않음을 보장한다.</p>
 *
 * <p>heartbeat 핸들은 Story 5에서 스케줄러가 설정하며, deregister 시
 * {@link EmitterRegistry}가 {@link #cancelHeartbeat()}를 호출하여 정리한다.</p>
 *
 * @since 2026-05
 */
public final class SseConnection {

    @Getter
    private final UUID connectionId;

    @Getter
    private final UUID userId;

    @Getter
    private final SseEmitter emitter;

    private final ReentrantLock sendLock = new ReentrantLock();
    private final AtomicReference<ScheduledFuture<?>> heartbeat = new AtomicReference<>();

    /**
     * 연결 정보를 담는 SseConnection을 생성한다.
     *
     * @param connectionId 연결 고유 ID (null 불가)
     * @param userId       연결 소유자 ID (null 불가)
     * @param emitter      Spring MVC SSE 이미터 (null 불가)
     * @throws IllegalArgumentException connectionId, userId, emitter 중 하나라도 null인 경우
     * @since 2026-05
     */
    public SseConnection(final UUID connectionId, final UUID userId, final SseEmitter emitter) {
        if (connectionId == null) {
            throw new IllegalArgumentException("connectionId must not be null");
        }
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (emitter == null) {
            throw new IllegalArgumentException("emitter must not be null");
        }
        this.connectionId = connectionId;
        this.userId = userId;
        this.emitter = emitter;
    }

    /**
     * SSE 이벤트를 sendLock으로 직렬화하여 전송한다.
     *
     * <p>동시에 여러 스레드가 같은 연결에 이벤트를 전송하더라도 스트림 interleaving이 발생하지 않는다.
     * IOException 발생 시 호출자가 해당 연결을 {@link EmitterRegistry}에서 deregister해야 한다.</p>
     *
     * @param event 전송할 SSE 이벤트 빌더
     * @throws IOException 이미터 전송 중 I/O 오류가 발생한 경우
     * @since 2026-05
     */
    public void send(final SseEmitter.SseEventBuilder event) throws IOException {
        this.sendLock.lock();
        try {
            this.emitter.send(event);
        } finally {
            this.sendLock.unlock();
        }
    }

    /**
     * heartbeat ScheduledFuture를 교체 설정한다.
     *
     * <p>기존 future가 존재하면 cancel 후 새 future를 설정한다.
     * Story 5 heartbeat 스케줄러가 연결 등록 직후 이 메서드를 호출한다.</p>
     *
     * @param future 등록할 heartbeat ScheduledFuture (null 허용 — null이면 현재 핸들을 제거만 함)
     * @since 2026-05
     */
    public void setHeartbeat(final ScheduledFuture<?> future) {
        final ScheduledFuture<?> previous = this.heartbeat.getAndSet(future);
        if (previous != null) {
            previous.cancel(false);
        }
    }

    /**
     * heartbeat를 idempotent하게 취소한다.
     *
     * <p>이미 취소되었거나 설정된 적 없으면 아무 동작도 하지 않는다.
     * {@link EmitterRegistry#deregister}가 내부적으로 이 메서드를 호출한다.</p>
     *
     * @since 2026-05
     */
    public void cancelHeartbeat() {
        final ScheduledFuture<?> f = this.heartbeat.getAndSet(null);
        if (f != null) {
            f.cancel(false);
        }
    }
}
