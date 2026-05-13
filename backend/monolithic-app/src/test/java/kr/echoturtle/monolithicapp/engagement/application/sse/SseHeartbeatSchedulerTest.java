package kr.echoturtle.monolithicapp.engagement.application.sse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

/**
 * {@link SseHeartbeatScheduler} 단위 테스트.
 *
 * <p>Happy 40% / Edge 30% / Negative 30% 비율을 준수한다.</p>
 *
 * <p><b>ping event id 미설정 검증 전략</b>:
 * {@link SseEmitter.SseEventBuilder}는 Spring 내부 구현체({@code SseEventBuilderImpl})이다.
 * Mockito spy로 intercepte가 불가하므로 ArgumentCaptor로 캡처한 후
 * Spring의 {@code SseEventBuilderImpl.build()}를 reflection으로 호출하여
 * SSE wire 형식으로 직렬화하고 {@code id:} 필드 부재를 검증한다.
 * Spring 6.2.x SSE wire 형식: {@code event:ping\n:keepalive\ndata:\n-\n\n}</p>
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("SseHeartbeatScheduler 단위 테스트")
class SseHeartbeatSchedulerTest {

    @Mock
    private EmitterRegistry registry;

    private SseHeartbeatScheduler scheduler;

    @BeforeEach
    void setUp() {
        this.scheduler = new SseHeartbeatScheduler(this.registry);
    }

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 ping fan-out")
    class HappyPath {

        @Test
        @DisplayName("2개 레이드 각 2개 연결에 ping 이벤트를 모두 전송한다")
        void sendHeartbeat_multipleRaidsAndConnections_pingFanOut() throws IOException {
            final UUID raidId1 = UUID.randomUUID();
            final UUID raidId2 = UUID.randomUUID();
            final UUID connId1a = UUID.randomUUID();
            final UUID connId1b = UUID.randomUUID();
            final UUID connId2a = UUID.randomUUID();
            final UUID connId2b = UUID.randomUUID();
            final SseConnection conn1a = mockConnection();
            final SseConnection conn1b = mockConnection();
            final SseConnection conn2a = mockConnection();
            final SseConnection conn2b = mockConnection();

            given(registry.openConnectionCount()).willReturn(4);
            given(registry.getAllRaidIds()).willReturn(Set.of(raidId1, raidId2));
            given(registry.getByRaidId(raidId1)).willReturn(Map.of(connId1a, conn1a, connId1b, conn1b));
            given(registry.getByRaidId(raidId2)).willReturn(Map.of(connId2a, conn2a, connId2b, conn2b));

            scheduler.sendHeartbeat();

            then(conn1a).should().send(any(SseEmitter.SseEventBuilder.class));
            then(conn1b).should().send(any(SseEmitter.SseEventBuilder.class));
            then(conn2a).should().send(any(SseEmitter.SseEventBuilder.class));
            then(conn2b).should().send(any(SseEmitter.SseEventBuilder.class));
        }

        @Test
        @DisplayName("ping 이벤트의 name이 'ping'으로 전송되고 id가 설정되지 않는다")
        void sendHeartbeat_singleConnection_pingEventNameIsPingAndNoId() throws IOException {
            final UUID raidId = UUID.randomUUID();
            final UUID connId = UUID.randomUUID();
            final SseConnection conn = mockConnection();

            given(registry.openConnectionCount()).willReturn(1);
            given(registry.getAllRaidIds()).willReturn(Set.of(raidId));
            given(registry.getByRaidId(raidId)).willReturn(Map.of(connId, conn));

            final ArgumentCaptor<SseEmitter.SseEventBuilder> builderCaptor =
                    ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);

            scheduler.sendHeartbeat();

            then(conn).should().send(builderCaptor.capture());

            // 캡처된 builder를 SSE wire 형식으로 직렬화하여 name=ping, id 미포함 검증
            final String sseWireOutput = serializeSseEvent(builderCaptor.getValue());
            // Spring 6.2.x wire 형식: "event:ping\n:keepalive\ndata:\n-\n\n"
            assertThat(sseWireOutput).contains("event:ping");
            // Last-Event-ID 오염 방지 계약: ping event에 id 절대 미설정 (ADR Anti-pattern)
            assertThat(sseWireOutput).doesNotContain("id:");
        }

        @Test
        @DisplayName("정상 ping 전송 시 deregister는 호출되지 않는다")
        void sendHeartbeat_successfulPing_doesNotDeregister() throws IOException {
            final UUID raidId = UUID.randomUUID();
            final UUID connId = UUID.randomUUID();
            final SseConnection conn = mockConnection();

            given(registry.openConnectionCount()).willReturn(1);
            given(registry.getAllRaidIds()).willReturn(Set.of(raidId));
            given(registry.getByRaidId(raidId)).willReturn(Map.of(connId, conn));

            scheduler.sendHeartbeat();

            then(registry).should(never()).deregister(any(), any());
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("openConnectionCount가 0이면 getAllRaidIds와 ping send를 호출하지 않는다")
        void sendHeartbeat_noOpenConnections_skipsRegistryTraversal() {
            given(registry.openConnectionCount()).willReturn(0);

            scheduler.sendHeartbeat();

            then(registry).should(never()).getAllRaidIds();
            then(registry).should(never()).getByRaidId(any());
            then(registry).should(never()).deregister(any(), any());
        }

        @Test
        @DisplayName("레이드 ID 집합이 비어있으면 getByRaidId와 send를 호출하지 않는다")
        void sendHeartbeat_emptyRaidIdSet_noSendCalled() {
            given(registry.openConnectionCount()).willReturn(1);
            given(registry.getAllRaidIds()).willReturn(Set.of());

            scheduler.sendHeartbeat();

            then(registry).should(never()).getByRaidId(any());
        }

        @Test
        @DisplayName("단일 레이드에 단일 연결이 있을 때 ping을 정확히 1회 전송한다")
        void sendHeartbeat_singleRaidSingleConnection_pingSentOnce() throws IOException {
            final UUID raidId = UUID.randomUUID();
            final UUID connId = UUID.randomUUID();
            final SseConnection conn = mockConnection();

            given(registry.openConnectionCount()).willReturn(1);
            given(registry.getAllRaidIds()).willReturn(Set.of(raidId));
            given(registry.getByRaidId(raidId)).willReturn(Map.of(connId, conn));

            scheduler.sendHeartbeat();

            then(conn).should().send(any(SseEmitter.SseEventBuilder.class));
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — 예외 경로")
    class NegativeTest {

        @Test
        @DisplayName("특정 연결에서 IOException 발생 시 해당 연결만 deregister하고 나머지는 정상 전송한다")
        void sendHeartbeat_ioException_deregistersOnlyFailingConnection() throws IOException {
            final UUID raidId = UUID.randomUUID();
            final UUID failingConnId = UUID.randomUUID();
            final UUID healthyConnId = UUID.randomUUID();
            final SseConnection failingConn = mockConnection();
            final SseConnection healthyConn = mockConnection();

            given(registry.openConnectionCount()).willReturn(2);
            given(registry.getAllRaidIds()).willReturn(Set.of(raidId));
            given(registry.getByRaidId(raidId)).willReturn(
                    Map.of(failingConnId, failingConn, healthyConnId, healthyConn));
            doThrow(new IOException("broken pipe"))
                    .when(failingConn).send(any(SseEmitter.SseEventBuilder.class));

            scheduler.sendHeartbeat();

            then(registry).should().deregister(raidId, failingConnId);
            then(registry).should(never()).deregister(raidId, healthyConnId);
            then(healthyConn).should().send(any(SseEmitter.SseEventBuilder.class));
        }

        @Test
        @DisplayName("특정 연결에서 IllegalStateException 발생 시 해당 연결만 deregister한다")
        void sendHeartbeat_illegalStateException_deregistersOnlyFailingConnection() throws IOException {
            final UUID raidId = UUID.randomUUID();
            final UUID failingConnId = UUID.randomUUID();
            final UUID healthyConnId = UUID.randomUUID();
            final SseConnection failingConn = mockConnection();
            final SseConnection healthyConn = mockConnection();

            given(registry.openConnectionCount()).willReturn(2);
            given(registry.getAllRaidIds()).willReturn(Set.of(raidId));
            given(registry.getByRaidId(raidId)).willReturn(
                    Map.of(failingConnId, failingConn, healthyConnId, healthyConn));
            doThrow(new IllegalStateException("emitter completed"))
                    .when(failingConn).send(any(SseEmitter.SseEventBuilder.class));

            scheduler.sendHeartbeat();

            then(registry).should().deregister(raidId, failingConnId);
            then(registry).should(never()).deregister(raidId, healthyConnId);
        }

        @Test
        @DisplayName("모든 연결에서 IOException 발생 시 각각 deregister를 호출한다")
        void sendHeartbeat_allConnectionsFail_deregistersAll() throws IOException {
            final UUID raidId = UUID.randomUUID();
            final UUID connId1 = UUID.randomUUID();
            final UUID connId2 = UUID.randomUUID();
            final SseConnection conn1 = mockConnection();
            final SseConnection conn2 = mockConnection();

            given(registry.openConnectionCount()).willReturn(2);
            given(registry.getAllRaidIds()).willReturn(Set.of(raidId));
            given(registry.getByRaidId(raidId)).willReturn(Map.of(connId1, conn1, connId2, conn2));
            doThrow(new IOException("timeout")).when(conn1).send(any(SseEmitter.SseEventBuilder.class));
            doThrow(new IOException("timeout")).when(conn2).send(any(SseEmitter.SseEventBuilder.class));

            scheduler.sendHeartbeat();

            then(registry).should().deregister(raidId, connId1);
            then(registry).should().deregister(raidId, connId2);
        }
    }

    /**
     * 의존성 없이 SseConnection mock을 생성한다.
     *
     * <p>{@code SseHeartbeatScheduler}의 {@code ping()} 메서드는
     * Map의 key에서 connectionId를 직접 사용하므로
     * {@link SseConnection#getConnectionId()}를 stubbing 할 필요가 없다.</p>
     *
     * @return SseConnection mock
     */
    private SseConnection mockConnection() {
        return mock(SseConnection.class);
    }

    /**
     * SSE 이벤트 빌더를 wire 형식 문자열로 직렬화한다.
     *
     * <p>{@link SseEmitter.SseEventBuilder}는 Spring 내부 {@code SseEventBuilderImpl}이며
     * {@code build()} 메서드로 {@code Set<DataWithMediaType>}을 생성한다.
     * reflection으로 {@code build()}를 호출하고 각 항목의 data 필드를 추출하여
     * SSE wire 형식 문자열로 조합한다.</p>
     *
     * <p>Spring 6.2.x의 실제 wire 형식 예시:
     * {@code "event:ping\n:keepalive\ndata:\n-\n\n"}</p>
     *
     * @param builder 검증할 SSE 이벤트 빌더
     * @return SSE wire 형식 문자열
     */
    private String serializeSseEvent(final SseEmitter.SseEventBuilder builder) {
        try {
            // Spring 내부 SseEventBuilderImpl.build() 호출로 DataWithMediaType Set 추출
            final Method buildMethod = builder.getClass().getDeclaredMethod("build");
            buildMethod.setAccessible(true);
            @SuppressWarnings("unchecked")
            final Set<Object> dataWithMediaTypes = (Set<Object>) buildMethod.invoke(builder);

            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            for (final Object item : dataWithMediaTypes) {
                // ResponseBodyEmitter.DataWithMediaType 내부 data 필드 추출
                final java.lang.reflect.Field dataField = item.getClass().getDeclaredField("data");
                dataField.setAccessible(true);
                final Object data = dataField.get(item);
                bos.write(data.toString().getBytes(StandardCharsets.UTF_8));
            }
            return bos.toString(StandardCharsets.UTF_8);
        } catch (final Exception e) {
            fail("SseEventBuilderImpl 내부 구조 변경 감지 — test 갱신 필요: " + e.getMessage());
            return "";
        }
    }
}
