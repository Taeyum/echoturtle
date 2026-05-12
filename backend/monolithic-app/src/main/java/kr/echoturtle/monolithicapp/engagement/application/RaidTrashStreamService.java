package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.application.port.in.SubscribeRaidTrashStreamUseCase;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidAccessAuthorizer;
import kr.echoturtle.monolithicapp.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.SseConnection;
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
 * 본 서비스는 참여자 권한 확인({@link RaidAccessAuthorizer}) →
 * connectionId 발급 → emitter 생성 → {@link EmitterRegistry} 등록 →
 * 콜백 설정 → emitter 반환 순서로 처리한다.</p>
 *
 * <p>{@link SseEmitter}는 long-lived stream이므로 {@code @Transactional} 적용을 생략한다.</p>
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

    private final RaidAccessAuthorizer accessAuthorizer;
    private final EmitterRegistry emitterRegistry;

    /**
     * 레이드 쓰레기 탐지 스트림에 구독하고 SSE 이미터를 반환한다.
     *
     * <p>참여자 권한 확인 → connectionId 발급 → emitter 생성 → registry 등록 →
     * 콜백(completion/timeout/error) 등록 → emitter 반환 순서로 처리한다.
     * lastEventId는 Story 04 재연결 재생에서 wire할 예정이며 현재는 수신만 한다.</p>
     *
     * @param userId      연결 소유자 사용자 ID (null 불가)
     * @param raidId      구독 대상 레이드 ID (null 불가)
     * @param lastEventId 재연결 시 마지막 수신 이벤트 ID (nullable)
     * @return 연결된 {@link SseEmitter}
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException
     *         참여자가 아닌 경우 (RAID_ACCESS_DENIED)
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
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

        if (lastEventId != null && !lastEventId.isBlank()) {
            log.debug("lastEventId={} (replay wire deferred to Story 04)", lastEventId);
        }

        final UUID connectionId = UUID.randomUUID();
        final SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        final SseConnection connection = new SseConnection(connectionId, userId, emitter);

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

        try {
            connection.send(SseEmitter.event().comment("connected"));
        } catch (final IOException e) {
            this.emitterRegistry.deregister(raidId, connectionId);
            emitter.completeWithError(e);
            throw new IllegalStateException("failed to initialize SSE connection", e);
        }

        log.info("SSE connection established raidId={} connectionId={} userId={}", raidId, connectionId, userId);
        return emitter;
    }
}
