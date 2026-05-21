package kr.echoturtle.monolithicapp.engagement.application.sse;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 활성 SSE 연결을 레이드 ID 단위로 보관하는 인메모리 레지스트리.
 *
 * <p>내부 구조: {@code ConcurrentHashMap<raidId, ConcurrentHashMap<connectionId, SseConnection>>}
 * 로 구성되어 레이드별 독립적인 동시성 제어를 제공한다.
 * 모든 공개 메서드는 {@link ConcurrentHashMap}의 thread-safe 연산만 사용하므로
 * 외부 동기화 없이 다중 스레드에서 안전하게 호출할 수 있다.</p>
 *
 * <p><b>단일 Pod 전제</b>: 본 구현은 Phase 1 단일 pod 배포를 전제한다.
 * 수평 확장 시에는 Redis Pub/Sub 또는 분산 레지스트리로 교체해야 한다.</p>
 *
 * @since 2026-05
 */
@Component
public class EmitterRegistry {

    private final ConcurrentHashMap<UUID, ConcurrentHashMap<UUID, SseConnection>> registry =
            new ConcurrentHashMap<>();

    /**
     * 레이드 ID에 SSE 연결을 등록한다.
     *
     * @param raidId 구독 대상 레이드 ID (null 불가)
     * @param conn   등록할 SSE 연결 정보 (null 불가)
     * @throws IllegalArgumentException raidId 또는 conn이 null인 경우
     * @since 2026-05
     */
    public void register(final UUID raidId, final SseConnection conn) {
        if (raidId == null) {
            throw new IllegalArgumentException("raidId must not be null");
        }
        if (conn == null) {
            throw new IllegalArgumentException("conn must not be null");
        }
        this.registry
                .computeIfAbsent(raidId, ignored -> new ConcurrentHashMap<>())
                .put(conn.getConnectionId(), conn);
    }

    /**
     * 레이드 ID에서 특정 connectionId의 SSE 연결을 제거한다.
     *
     * <p>미등록 connectionId에 대해 idempotent하게 동작한다(예외 없음).
     * 마지막 연결이 제거되면 해당 raidId 엔트리도 atomic하게 정리된다.
     * 제거된 연결이 있으면 {@link SseConnection#cancelHeartbeat()}를 호출하여 heartbeat를 정리한다.
     * {@link ConcurrentHashMap#compute}를 사용하여 inner map 조작과 엔트리 제거가 atomic하게 수행된다.</p>
     *
     * @param raidId       구독 대상 레이드 ID (null 불가)
     * @param connectionId 제거할 연결 ID (null 불가)
     * @throws IllegalArgumentException raidId 또는 connectionId가 null인 경우
     * @since 2026-05
     */
    public void deregister(final UUID raidId, final UUID connectionId) {
        if (raidId == null) {
            throw new IllegalArgumentException("raidId must not be null");
        }
        if (connectionId == null) {
            throw new IllegalArgumentException("connectionId must not be null");
        }
        final SseConnection[] removed = new SseConnection[1];
        this.registry.compute(raidId, (key, connections) -> {
            if (connections == null) {
                return null;
            }
            removed[0] = connections.remove(connectionId);
            return connections.isEmpty() ? null : connections;
        });
        if (removed[0] != null) {
            removed[0].cancelHeartbeat();
        }
    }

    /**
     * 특정 레이드에 연결된 모든 SSE 연결을 connectionId를 키로 하는 불변 snapshot Map으로 반환한다.
     *
     * <p>해당 raidId의 연결이 없으면 빈 Map을 반환한다.
     * 반환된 Map은 {@link Map#copyOf}로 생성된 불변 snapshot이므로
     * 이터레이션 중 레지스트리 변경에 영향받지 않는다.</p>
     *
     * @param raidId 조회 대상 레이드 ID (null 불가)
     * @return connectionId → SseConnection 불변 snapshot Map, 없으면 {@link Map#of()} 반환
     * @throws IllegalArgumentException raidId가 null인 경우
     * @since 2026-05
     */
    public Map<UUID, SseConnection> getByRaidId(final UUID raidId) {
        if (raidId == null) {
            throw new IllegalArgumentException("raidId must not be null");
        }
        final ConcurrentHashMap<UUID, SseConnection> connections = this.registry.get(raidId);
        if (connections == null) {
            return Map.of();
        }
        return Map.copyOf(connections);
    }

    /**
     * 특정 레이드에 연결된 SSE 연결 수를 반환한다.
     *
     * @param raidId 조회 대상 레이드 ID (null 불가)
     * @return 해당 레이드의 활성 연결 수 (연결 없으면 0)
     * @throws IllegalArgumentException raidId가 null인 경우
     * @since 2026-05
     */
    public int count(final UUID raidId) {
        if (raidId == null) {
            throw new IllegalArgumentException("raidId must not be null");
        }
        final ConcurrentHashMap<UUID, SseConnection> connections = this.registry.get(raidId);
        return connections == null ? 0 : connections.size();
    }

    /**
     * 현재 레지스트리에 등록된 모든 레이드 ID의 snapshot을 반환한다.
     *
     * <p>반환 시점의 키 집합을 {@link java.util.Set#copyOf}로 복사하므로
     * 이터레이션 도중 레지스트리가 변경되어도 ConcurrentModificationException이 발생하지 않는다.
     * {@link SseHeartbeatScheduler}가 모든 레이드를 순회할 때 사용한다.</p>
     *
     * @return 현재 활성 레이드 ID의 불변 snapshot Set (비어있을 수 있음)
     * @since 2026-05
     */
    public java.util.Set<UUID> getAllRaidIds() {
        return java.util.Set.copyOf(this.registry.keySet());
    }

    /**
     * 전체 레지스트리의 활성 SSE 연결 총 수를 반환한다.
     *
     * @return 모든 레이드에 걸쳐 활성 연결의 합계
     * @since 2026-05
     */
    public int openConnectionCount() {
        return this.registry.values().stream()
                .mapToInt(ConcurrentHashMap::size)
                .sum();
    }
}
