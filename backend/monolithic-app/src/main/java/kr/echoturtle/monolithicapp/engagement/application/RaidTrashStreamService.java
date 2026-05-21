package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.application.port.in.SubscribeRaidTrashStreamUseCase;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidAccessAuthorizer;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashDetectionReplayPort;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidTrashDetectionReplayPort.ReplayItem;
import kr.echoturtle.monolithicapp.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.SseConnection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 쓰레기 탐지 실시간 스트림 구독 application service.
 *
 * <p>ticket 인증은 Controller가 완료한 후 userId와 raidId를 전달하므로
 * 본 서비스는 참여자 권한 확인({@link RaidAccessAuthorizer}) →
 * connectionId 발급 → emitter 생성 → {@link EmitterRegistry} 등록 →
 * "connected" comment 송신 → Last-Event-ID 기반 replay 백필 →
 * 콜백 설정 → emitter 반환 순서로 처리한다.</p>
 *
 * <p>선등록 보장: registry 등록을 replay 보다 먼저 수행하여
 * 등록↔replay 사이에 도착한 live event 가 emitter 로 전달되도록 한다.</p>
 *
 * <p>{@link SseEmitter}는 long-lived stream이므로 {@code @Transactional} 적용을 생략한다.
 * replay 조회 트랜잭션은 {@link RaidTrashDetectionReplayPort} 구현체 내부에서 관리한다.</p>
 *
 * <p>emitter timeout은 30분으로 설정하며, Spring 기본(30s) 대신 명시적으로 지정한다.
 * heartbeat 및 연결 유지 로직은 Story 5 스케줄러에서 처리한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RaidTrashStreamService implements SubscribeRaidTrashStreamUseCase {

    private static final long EMITTER_TIMEOUT_MS = 30L * 60L * 1000L;

    /**
     * 쓰레기 검출 SSE event name — FE wire identifier.
     *
     * <p>InMemoryRaidTrashStreamPublisher 의 EVENT_NAME 과 동일 값을 유지해야 한다.
     * application 계층이 infrastructure 를 직접 참조하지 않도록 복사한다.</p>
     */
    private static final String TRASH_DETECTED_EVENT_NAME = "trash-detected";

    private final RaidAccessAuthorizer accessAuthorizer;
    private final EmitterRegistry emitterRegistry;
    private final RaidTrashDetectionReplayPort replayPort;

    /**
     * 레이드 쓰레기 탐지 스트림에 구독하고 SSE 이미터를 반환한다.
     *
     * <p>참여자 권한 확인 → connectionId 발급 → emitter 생성 →
     * registry 선등록 → "connected" comment 송신 →
     * lastEventId 가 있으면 replay 백필 → 콜백 등록 → emitter 반환 순서로 처리한다.</p>
     *
     * @param userId      연결 소유자 사용자 ID (null 불가)
     * @param raidId      구독 대상 레이드 ID (null 불가)
     * @param lastEventId 재연결 시 마지막 수신 이벤트 ID (nullable)
     * @return 연결된 {@link SseEmitter}
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException
     *         참여자가 아닌 경우 (RAID_ACCESS_DENIED)
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
     * @throws IllegalStateException    초기 "connected" comment 전송에 실패한 경우
     * @since 2026-05
     */
    @Override
    public SseEmitter subscribe(final UUID userId, final UUID raidId, final String lastEventId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (raidId == null) {
            throw new IllegalArgumentException("raidId must not be null");
        }

        this.accessAuthorizer.assertCanSubscribe(userId, raidId);

        final UUID connectionId = UUID.randomUUID();
        final SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        final SseConnection connection = new SseConnection(connectionId, userId, emitter);

        // 선등록: live event 가 replay 이전에 도착해도 emitter 로 전달되도록 먼저 등록
        this.emitterRegistry.register(raidId, connection);

        emitter.onCompletion(() -> {
            this.emitterRegistry.deregister(raidId, connectionId);
            log.info("SSE connection completed raidId={} connectionId={} userId={}", raidId, connectionId, userId);
        });
        emitter.onTimeout(() -> {
            log.info("SSE connection timeout raidId={} connectionId={}", raidId, connectionId);
            this.emitterRegistry.deregister(raidId, connectionId);
            emitter.complete();
        });
        emitter.onError(ex -> {
            this.emitterRegistry.deregister(raidId, connectionId);
            log.warn("SSE connection error raidId={} connectionId={} userId={} error={}", raidId, connectionId, userId, ex.getMessage());
        });

        this.sendConnectedComment(raidId, connection);

        // replay 백필: lastEventId 가 있으면 미수신 구간 이벤트를 순서대로 전송
        if (lastEventId != null && !lastEventId.isBlank()) {
            this.replayMissedDetections(raidId, connection, lastEventId);
        }

        log.info("SSE connection established raidId={} connectionId={} userId={}", raidId, connectionId, userId);
        return emitter;
    }

    /**
     * 미수신 구간 검출 이벤트를 순서대로 전송한다.
     *
     * <p>전송 중 IOException 발생 시 해당 emitter 를 completeWithError 처리하고 deregister 한 후 반환한다.
     * 나머지 이벤트는 전송하지 않는다.</p>
     *
     * @param raidId      레이드 ID
     * @param connection  replay 대상 SSE 연결
     * @param lastEventId 마지막으로 수신한 SSE event id
     * @since 2026-05
     */
    private void replayMissedDetections(
            final UUID raidId,
            final SseConnection connection,
            final String lastEventId
    ) {
        final UUID connectionId = connection.getConnectionId();
        try {
            final List<ReplayItem> items = this.replayPort.findAfter(raidId, lastEventId);
            for (final ReplayItem item : items) {
                connection.send(SseEmitter.event()
                        .id(item.eventId())
                        .name(TRASH_DETECTED_EVENT_NAME)
                        .data(item.payload()));
            }
        } catch (final IOException e) {
            this.cleanupReplayFailure(raidId, connection, connectionId, e);
        } catch (final RuntimeException e) {
            this.cleanupReplayFailure(raidId, connection, connectionId, e);
        }
    }

    private void cleanupReplayFailure(
            final UUID raidId,
            final SseConnection connection,
            final UUID connectionId,
            final Exception cause
    ) {
        log.debug("replay 실패 raidId={} connectionId={}", raidId, connectionId, cause);
        try {
            connection.getEmitter().completeWithError(cause);
        } catch (final RuntimeException ignored) {
            log.trace("replay failure cleanup completeWithError ignored raidId={} connectionId={}",
                    raidId, connectionId);
        }
        this.emitterRegistry.deregister(raidId, connectionId);
    }

    private void sendConnectedComment(final UUID raidId, final SseConnection connection) {
        final UUID connectionId = connection.getConnectionId();
        try {
            connection.send(SseEmitter.event().comment("connected"));
        } catch (final IOException | IllegalStateException e) {
            this.emitterRegistry.deregister(raidId, connectionId);
            try {
                connection.getEmitter().completeWithError(e);
            } catch (final RuntimeException ignored) {
                log.trace("SSE initialization cleanup completeWithError ignored raidId={} connectionId={}",
                        raidId, connectionId);
            }
            throw new IllegalStateException("failed to initialize SSE connection", e);
        }
    }
}
