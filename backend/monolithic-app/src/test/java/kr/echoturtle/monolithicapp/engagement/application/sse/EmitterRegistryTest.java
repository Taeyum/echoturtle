package kr.echoturtle.monolithicapp.engagement.application.sse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link EmitterRegistry} 단위 테스트.
 *
 * <p>thread-safe 레지스트리의 register·deregister·조회 계약을 검증한다.
 * Happy 40% / Edge 30% / Negative 30% 비율을 준수한다.</p>
 *
 * @since 2026-05
 */
@DisplayName("EmitterRegistry 단위 테스트")
class EmitterRegistryTest {

    private EmitterRegistry registry;

    @BeforeEach
    void setUp() {
        this.registry = new EmitterRegistry();
    }

    private SseConnection connection(final UUID userId) {
        return new SseConnection(UUID.randomUUID(), userId, new SseEmitter());
    }

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 등록·조회")
    class HappyPath {

        @Test
        @DisplayName("register 후 getByRaidId는 등록된 연결을 Map으로 반환한다")
        void register_thenGetByRaidId_returnsConnectionInMap() {
            final UUID raidId = UUID.randomUUID();
            final SseConnection conn = connection(UUID.randomUUID());

            registry.register(raidId, conn);

            final Map<UUID, SseConnection> result = registry.getByRaidId(raidId);
            assertThat(result).containsEntry(conn.getConnectionId(), conn);
        }

        @Test
        @DisplayName("register 후 count는 1을 반환한다")
        void register_thenCount_returnsOne() {
            final UUID raidId = UUID.randomUUID();
            registry.register(raidId, connection(UUID.randomUUID()));

            assertThat(registry.count(raidId)).isEqualTo(1);
        }

        @Test
        @DisplayName("서로 다른 raidId의 연결은 격리된다")
        void register_differentRaidIds_areIsolated() {
            final UUID raidId1 = UUID.randomUUID();
            final UUID raidId2 = UUID.randomUUID();
            final SseConnection conn1 = connection(UUID.randomUUID());
            final SseConnection conn2 = connection(UUID.randomUUID());

            registry.register(raidId1, conn1);
            registry.register(raidId2, conn2);

            assertThat(registry.getByRaidId(raidId1)).containsEntry(conn1.getConnectionId(), conn1);
            assertThat(registry.getByRaidId(raidId2)).containsEntry(conn2.getConnectionId(), conn2);
        }

        @Test
        @DisplayName("openConnectionCount는 모든 raidId 연결 수의 합을 반환한다")
        void openConnectionCount_returnsSumOfAllConnections() {
            final UUID raidId1 = UUID.randomUUID();
            final UUID raidId2 = UUID.randomUUID();
            registry.register(raidId1, connection(UUID.randomUUID()));
            registry.register(raidId1, connection(UUID.randomUUID()));
            registry.register(raidId2, connection(UUID.randomUUID()));

            assertThat(registry.openConnectionCount()).isEqualTo(3);
        }

        @Test
        @DisplayName("초기 상태에서 openConnectionCount는 0을 반환한다")
        void emptyRegistry_openConnectionCount_returnsZero() {
            assertThat(registry.openConnectionCount()).isZero();
        }

        @Test
        @DisplayName("getAllRaidIds는 register된 모든 raidId를 포함하는 snapshot Set을 반환한다")
        void getAllRaidIds_returnsSnapshotOfAllRegisteredRaidIds() {
            final UUID raidId1 = UUID.randomUUID();
            final UUID raidId2 = UUID.randomUUID();
            registry.register(raidId1, connection(UUID.randomUUID()));
            registry.register(raidId2, connection(UUID.randomUUID()));

            final java.util.Set<UUID> result = registry.getAllRaidIds();

            assertThat(result).containsExactlyInAnyOrder(raidId1, raidId2);
        }

        @Test
        @DisplayName("getAllRaidIds 반환 Set은 불변이다 — 수정 시 UnsupportedOperationException을 던진다")
        void getAllRaidIds_returnedSetIsImmutable() {
            final UUID raidId = UUID.randomUUID();
            registry.register(raidId, connection(UUID.randomUUID()));

            final java.util.Set<UUID> result = registry.getAllRaidIds();

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> result.add(UUID.randomUUID()))
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("동일 raidId에 다중 연결을 등록할 수 있다")
        void register_sameRaidId_multipleConnections() {
            final UUID raidId = UUID.randomUUID();
            final SseConnection conn1 = connection(UUID.randomUUID());
            final SseConnection conn2 = connection(UUID.randomUUID());

            registry.register(raidId, conn1);
            registry.register(raidId, conn2);

            assertThat(registry.count(raidId)).isEqualTo(2);
            final Map<UUID, SseConnection> result = registry.getByRaidId(raidId);
            assertThat(result).containsEntry(conn1.getConnectionId(), conn1)
                              .containsEntry(conn2.getConnectionId(), conn2);
        }

        @Test
        @DisplayName("deregister 후 getByRaidId는 빈 Map을 반환한다")
        void deregister_thenGetByRaidId_returnsEmpty() {
            final UUID raidId = UUID.randomUUID();
            final SseConnection conn = connection(UUID.randomUUID());
            registry.register(raidId, conn);

            registry.deregister(raidId, conn.getConnectionId());

            assertThat(registry.getByRaidId(raidId)).isEmpty();
        }

        @Test
        @DisplayName("미등록 raidId에 getByRaidId 호출 시 빈 Map을 반환한다")
        void getByRaidId_unregisteredRaidId_returnsEmptyMap() {
            final UUID unknownRaidId = UUID.randomUUID();

            final Map<UUID, SseConnection> result = registry.getByRaidId(unknownRaidId);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("getAllRaidIds는 모든 연결이 deregister된 raidId를 포함하지 않는다")
        void getAllRaidIds_afterAllDeregistered_doesNotContainRaidId() {
            final UUID raidId = UUID.randomUUID();
            final SseConnection conn = connection(UUID.randomUUID());
            registry.register(raidId, conn);
            registry.deregister(raidId, conn.getConnectionId());

            final java.util.Set<UUID> result = registry.getAllRaidIds();

            assertThat(result).doesNotContain(raidId);
        }

        @Test
        @DisplayName("deregister 후 raidId 엔트리가 정리되어 count는 0을 반환한다")
        void deregister_lastConnection_raidEntryCleanedUp() {
            final UUID raidId = UUID.randomUUID();
            final SseConnection conn = connection(UUID.randomUUID());
            registry.register(raidId, conn);

            registry.deregister(raidId, conn.getConnectionId());

            assertThat(registry.count(raidId)).isZero();
        }

        @Test
        @DisplayName("연결 중 하나를 deregister해도 나머지 연결은 유지된다")
        void deregister_oneOfMultipleConnections_othersRemain() {
            final UUID raidId = UUID.randomUUID();
            final SseConnection conn1 = connection(UUID.randomUUID());
            final SseConnection conn2 = connection(UUID.randomUUID());
            registry.register(raidId, conn1);
            registry.register(raidId, conn2);

            registry.deregister(raidId, conn1.getConnectionId());

            final Map<UUID, SseConnection> result = registry.getByRaidId(raidId);
            assertThat(result).doesNotContainKey(conn1.getConnectionId())
                              .containsEntry(conn2.getConnectionId(), conn2);
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — 예외 경로")
    class NegativeTest {

        @Test
        @DisplayName("register에 null raidId를 전달하면 IllegalArgumentException을 던진다")
        void register_nullRaidId_throwsIllegalArgumentException() {
            final SseConnection conn = connection(UUID.randomUUID());

            assertThatThrownBy(() -> registry.register(null, conn))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("register에 null connection을 전달하면 IllegalArgumentException을 던진다")
        void register_nullConnection_throwsIllegalArgumentException() {
            final UUID raidId = UUID.randomUUID();

            assertThatThrownBy(() -> registry.register(raidId, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("deregister에 미등록 connectionId를 전달해도 예외 없이 idempotent하게 동작한다")
        void deregister_unregisteredConnectionId_isIdempotent() {
            final UUID raidId = UUID.randomUUID();
            final UUID unknownConnectionId = UUID.randomUUID();

            registry.deregister(raidId, unknownConnectionId);
            assertThat(registry.count(raidId)).isZero();
        }

        @Test
        @DisplayName("getByRaidId에 null raidId를 전달하면 IllegalArgumentException을 던진다")
        void getByRaidId_nullRaidId_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> registry.getByRaidId(null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("count에 null raidId를 전달하면 IllegalArgumentException을 던진다")
        void count_nullRaidId_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> registry.count(null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("deregister에 null raidId를 전달하면 IllegalArgumentException을 던진다")
        void deregister_nullRaidId_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> registry.deregister(null, UUID.randomUUID()))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("deregister에 null connectionId를 전달하면 IllegalArgumentException을 던진다")
        void deregister_nullConnectionId_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> registry.deregister(UUID.randomUUID(), null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    // =========================================================================
    // Concurrent Test — 동시성 보장
    // =========================================================================

    @Nested
    @DisplayName("Concurrent Test — 동시 register·deregister 안전성")
    class ConcurrentTest {

        @Test
        @DisplayName("동시에 100건 register 후 모두 deregister 시 openConnectionCount가 0으로 수렴한다")
        void concurrent_register_then_deregister_eventuallyEmpty() throws Exception {
            final EmitterRegistry concurrentRegistry = new EmitterRegistry();
            final UUID raidId = UUID.randomUUID();
            final int count = 100;
            final ExecutorService es = Executors.newFixedThreadPool(16);
            final List<SseConnection> conns = IntStream.range(0, count)
                    .mapToObj(i -> new SseConnection(UUID.randomUUID(), UUID.randomUUID(), new SseEmitter()))
                    .toList();

            final CountDownLatch registerDone = new CountDownLatch(count);
            for (final SseConnection c : conns) {
                es.submit(() -> {
                    try {
                        concurrentRegistry.register(raidId, c);
                    } finally {
                        registerDone.countDown();
                    }
                });
            }
            assertThat(registerDone.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(concurrentRegistry.count(raidId)).isEqualTo(count);

            final CountDownLatch deregisterDone = new CountDownLatch(count);
            for (final SseConnection c : conns) {
                es.submit(() -> {
                    try {
                        concurrentRegistry.deregister(raidId, c.getConnectionId());
                    } finally {
                        deregisterDone.countDown();
                    }
                });
            }
            assertThat(deregisterDone.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(concurrentRegistry.count(raidId)).isZero();
            assertThat(concurrentRegistry.openConnectionCount()).isZero();

            es.shutdown();
        }
    }
}
