package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.port.in.SubscribeRaidTrashStreamUseCase;
import kr.echoturtle.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.engagement.application.sse.SseConnection;
import kr.echoturtle.engagement.application.sse.SseMetrics;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;

/**
 * 레이드 쓰레기 탐지 실시간 스트림 구독 application service.
 *
 * <p>ticket 인증은 Controller가 완료한 후 userId와 raidId를 전달하므로
 * 본 서비스는 참여자 권한 확인 → connectionId 발급 → emitter 생성 →
 * {@link EmitterRegistry} 등록 → "connected" comment 송신 → 콜백 설정 → emitter 반환 순서로 처리한다.</p>
 *
 * <p><b>선등록 보장</b>: registry 등록을 먼저 수행하여 등록 이후 도착한 live event가 emitter로 전달되도록 한다.</p>
 *
 * <p>{@link SseEmitter}는 long-lived stream이므로 {@code @Transactional} 적용을 생략한다.
 * 참여자 권한 확인은 readOnly 트랜잭션으로 처리한다.</p>
 *
 * <p><b>단일 Pod MVP 전제</b>: EmitterRegistry가 in-memory이므로 같은 Pod 내 구독자에게만
 * 이벤트가 전달된다. 멀티 Pod 확장 시 Redis Pub/Sub 또는 Kafka fan-out 후속 작업이 필요하다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RaidTrashStreamService implements SubscribeRaidTrashStreamUseCase {

    private static final long EMITTER_TIMEOUT_MS = 30L * 60L * 1000L;

    private final EngagementParticipationRepository participationRepository;
    private final EmitterRegistry emitterRegistry;
    private final SseMetrics sseMetrics;

    /**
     * 레이드 쓰레기 탐지 스트림에 구독하고 SSE 이미터를 반환한다.
     *
     * <p>참여자 권한 확인 → connectionId 발급 → emitter 생성 →
     * registry 선등록 → "connected" comment 송신 → 콜백 등록 → emitter 반환 순서로 처리한다.</p>
     *
     * @param userId 연결 소유자 사용자 ID (null 불가)
     * @param raidId 구독 대상 레이드 ID (null 불가)
     * @return 연결된 {@link SseEmitter}
     * @throws BusinessException 참여자가 아닌 경우 (FORBIDDEN)
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
     * @since 2026-05
     */
    @Override
    public SseEmitter subscribe(final UUID userId, final UUID raidId) {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (raidId == null) {
            throw new IllegalArgumentException("raidId must not be null");
        }

        this.assertParticipant(userId, raidId);

        final UUID connectionId = UUID.randomUUID();
        final SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        final SseConnection connection = new SseConnection(connectionId, userId, emitter);

        // 선등록: live event가 "connected" comment 송신 이전에 도착해도 emitter로 전달되도록 먼저 등록
        this.emitterRegistry.register(raidId, connection);

        emitter.onCompletion(() -> {
            this.emitterRegistry.deregister(raidId, connectionId);
            this.sseMetrics.incrementConnectionsClosed();
            log.info("SSE 연결 완료 raidId={} connectionId={} userId={}", raidId, connectionId, userId);
        });
        emitter.onTimeout(() -> {
            log.info("SSE 연결 timeout raidId={} connectionId={}", raidId, connectionId);
            this.emitterRegistry.deregister(raidId, connectionId);
            this.sseMetrics.incrementConnectionsClosed();
            emitter.complete();
        });
        emitter.onError(ex -> {
            this.emitterRegistry.deregister(raidId, connectionId);
            this.sseMetrics.incrementConnectionsClosed();
            log.warn("SSE 연결 오류 raidId={} connectionId={} userId={} error={}",
                    raidId, connectionId, userId, ex.getMessage());
        });

        this.sendConnectedComment(raidId, connection);

        log.info("SSE 연결 수립 raidId={} connectionId={} userId={}", raidId, connectionId, userId);
        return emitter;
    }

    private void assertParticipant(final UUID userId, final UUID raidId) {
        final boolean exists = this.participationRepository.existsByRaidIdAndUserId(raidId, userId);
        if (!exists) {
            throw new BusinessException(EngagementErrorCode.FORBIDDEN);
        }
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
                log.trace("SSE 초기화 cleanup completeWithError 무시 raidId={} connectionId={}",
                        raidId, connectionId);
            }
            throw new IllegalStateException("SSE 연결 초기화 실패", e);
        }
    }
}
