package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.port.out.RaidAccessAuthorizer;
import kr.echoturtle.monolithicapp.engagement.application.sse.EmitterRegistry;
import kr.echoturtle.monolithicapp.engagement.application.sse.SseConnection;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link RaidTrashStreamService} 단위 테스트.
 *
 * <p>{@link RaidAccessAuthorizer}와 {@link EmitterRegistry}를 Mock으로 대체하여
 * subscribe 흐름의 계약과 콜백 등록을 검증한다.
 * Happy 40% / Edge 30% / Negative 30% 비율을 준수한다.</p>
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidTrashStreamService 단위 테스트")
class RaidTrashStreamServiceTest {

    @Mock
    private RaidAccessAuthorizer accessAuthorizer;

    @Mock
    private EmitterRegistry emitterRegistry;

    private RaidTrashStreamService service;

    @BeforeEach
    void setUp() {
        this.service = new RaidTrashStreamService(this.accessAuthorizer, this.emitterRegistry);
    }

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 구독")
    class HappyPath {

        @Test
        @DisplayName("권한 확인 통과 시 SseEmitter를 반환한다")
        void subscribe_accessAllowed_returnsSseEmitter() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final SseEmitter result = service.subscribe(userId, raidId, null);

            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("subscribe 성공 시 EmitterRegistry.register가 호출된다")
        void subscribe_success_registersToRegistry() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            service.subscribe(userId, raidId, null);

            verify(emitterRegistry).register(eq(raidId), any(SseConnection.class));
        }

        @Test
        @DisplayName("등록된 SseConnection의 userId가 요청 userId와 일치한다")
        void subscribe_registeredConnection_hasCorrectUserId() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            service.subscribe(userId, raidId, null);

            final ArgumentCaptor<SseConnection> captor = ArgumentCaptor.forClass(SseConnection.class);
            verify(emitterRegistry).register(eq(raidId), captor.capture());
            assertThat(captor.getValue().getUserId()).isEqualTo(userId);
        }

        @Test
        @DisplayName("subscribe 성공 시 registry에 연결이 등록되고 emitter가 반환된다")
        void subscribe_success_registersAndReturnsEmitter() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final EmitterRegistry realRegistry = new EmitterRegistry();
            final RaidTrashStreamService realService = new RaidTrashStreamService(accessAuthorizer, realRegistry);

            final SseEmitter emitter = realService.subscribe(userId, raidId, null);

            assertThat(emitter).isNotNull();
            assertThat(realRegistry.count(raidId)).isEqualTo(1);
        }

        @Test
        @DisplayName("lastEventId 인자를 전달해도 정상 구독이 완료된다")
        void subscribe_withLastEventId_succeeds() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final SseEmitter result = service.subscribe(userId, raidId, "det-100");

            assertThat(result).isNotNull();
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("동일 raidId에 두 번 구독 시 각각 독립적인 connectionId가 발급된다")
        void subscribe_twiceSameRaidId_differentConnectionIds() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final EmitterRegistry realRegistry = new EmitterRegistry();
            final RaidTrashStreamService realService = new RaidTrashStreamService(accessAuthorizer, realRegistry);

            realService.subscribe(userId, raidId, null);
            realService.subscribe(userId, raidId, null);

            assertThat(realRegistry.count(raidId)).isEqualTo(2);
            final var connectionIds = realRegistry.getByRaidId(raidId).keySet();
            assertThat(connectionIds).hasSize(2);
        }

        @Test
        @DisplayName("onCompletion 콜백 발화 시 registry에서 deregister된다")
        void subscribe_onCompletionCallback_triggersDeregister() throws Exception {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final EmitterRegistry realRegistry = new EmitterRegistry();
            final RaidTrashStreamService realService = new RaidTrashStreamService(accessAuthorizer, realRegistry);

            final SseEmitter emitter = realService.subscribe(userId, raidId, null);
            assertThat(realRegistry.count(raidId)).isEqualTo(1);

            final java.lang.reflect.Field callbackField =
                    emitter.getClass().getSuperclass().getDeclaredField("completionCallback");
            callbackField.setAccessible(true);
            final Object defaultCallback = callbackField.get(emitter);
            final java.lang.reflect.Method runMethod =
                    defaultCallback.getClass().getDeclaredMethod("run");
            runMethod.setAccessible(true);
            runMethod.invoke(defaultCallback);

            assertThat(realRegistry.count(raidId)).isZero();
        }

        @Test
        @DisplayName("lastEventId가 null이면 accessAuthorizer는 정상 호출되고 emitter가 반환된다")
        void subscribe_nullLastEventId_stillSucceeds() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final SseEmitter result = service.subscribe(userId, raidId, null);

            verify(accessAuthorizer).assertCanSubscribe(userId, raidId);
            assertThat(result).isNotNull();
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — 예외 경로")
    class NegativeTest {

        @Test
        @DisplayName("accessAuthorizer가 RAID_ACCESS_DENIED를 던지면 BusinessException이 propagate된다")
        void subscribe_accessDenied_throwsBusinessException() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.RAID_ACCESS_DENIED))
                    .when(accessAuthorizer).assertCanSubscribe(userId, raidId);

            assertThatThrownBy(() -> service.subscribe(userId, raidId, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_ACCESS_DENIED));
        }

        @Test
        @DisplayName("권한 거부 시 EmitterRegistry.register가 호출되지 않는다")
        void subscribe_accessDenied_doesNotRegisterToRegistry() {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.RAID_ACCESS_DENIED))
                    .when(accessAuthorizer).assertCanSubscribe(userId, raidId);

            assertThatThrownBy(() -> service.subscribe(userId, raidId, null))
                    .isInstanceOf(BusinessException.class);

            verify(emitterRegistry, never()).register(any(), any());
        }

        @Test
        @DisplayName("userId가 null이면 IllegalArgumentException을 던진다")
        void subscribe_nullUserId_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> service.subscribe(null, UUID.randomUUID(), null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("raidId가 null이면 IllegalArgumentException을 던진다")
        void subscribe_nullRaidId_throwsIllegalArgumentException() {
            assertThatThrownBy(() -> service.subscribe(UUID.randomUUID(), null, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
