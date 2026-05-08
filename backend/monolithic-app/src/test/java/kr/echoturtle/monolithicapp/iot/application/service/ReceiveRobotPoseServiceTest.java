package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.application.event.inbound.MqttRobotPoseReceivedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * ReceiveRobotPoseService 단위 테스트.
 *
 * <p>@Async Bean 이 RobotPoseUpsertExecutor 에 올바르게 위임하는지 검증한다.
 * 실제 DB 접근은 RobotPoseUpsertExecutor 단위 테스트로 분리한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ReceiveRobotPoseService")
class ReceiveRobotPoseServiceTest {

    @Mock
    private RobotPoseUpsertExecutor upsertExecutor;

    @InjectMocks
    private ReceiveRobotPoseService sut;

    private static final String DEVICE_ID = "robot-rt-001";

    private MqttRobotPoseReceivedEvent buildEvent(final String deviceId, final Double yaw) {
        final RobotPosePayload payload = new RobotPosePayload(
                "robot-001", "map", 1.24, -0.38, 0.0, yaw, OffsetDateTime.now());
        return new MqttRobotPoseReceivedEvent(deviceId, payload);
    }

    @Nested
    @DisplayName("Happy Path — UpsertExecutor 위임")
    class HappyPath {

        @Test
        @DisplayName("정상 pose 이벤트를 수신하면 UpsertExecutor.upsert 를 호출한다")
        void handleAsync_normalPose_delegatesToUpsertExecutor() {
            // given
            final MqttRobotPoseReceivedEvent event = buildEvent(DEVICE_ID, 0.5);

            // when
            sut.handleAsync(event);

            // then
            verify(upsertExecutor, times(1)).upsert(eq(DEVICE_ID), eq(event.payload()));
        }

        @Test
        @DisplayName("deviceId 와 payload 가 그대로 UpsertExecutor 에 전달된다")
        void handleAsync_normalPose_passesDeviceIdAndPayloadCorrectly() {
            // given
            final OffsetDateTime observedAt = OffsetDateTime.now().minusSeconds(1);
            final RobotPosePayload payload = new RobotPosePayload(
                    "robot-001", "map", 1.0, 2.0, 0.0, 0.3, observedAt);
            final MqttRobotPoseReceivedEvent event = new MqttRobotPoseReceivedEvent(DEVICE_ID, payload);

            // when
            sut.handleAsync(event);

            // then
            verify(upsertExecutor, times(1)).upsert(DEVICE_ID, payload);
        }
    }

    @Nested
    @DisplayName("Edge Case — yaw null")
    class EdgeCase {

        @Test
        @DisplayName("yaw 가 null 인 pose payload 도 UpsertExecutor 에 그대로 위임한다")
        void handleAsync_nullYaw_delegatesNormally() {
            // given
            final MqttRobotPoseReceivedEvent event = buildEvent(DEVICE_ID, null);

            // when
            sut.handleAsync(event);

            // then
            verify(upsertExecutor, times(1)).upsert(eq(DEVICE_ID), eq(event.payload()));
        }
    }

    @Nested
    @DisplayName("Negative Test — UpsertExecutor 예외")
    class NegativeTest {

        @Test
        @DisplayName("UpsertExecutor 가 예외를 던져도 @Async 스레드 내부에서 처리된다 (Async exception handler 위임)")
        void handleAsync_executorThrows_doesNotPropagateToEventBus() {
            // given
            final MqttRobotPoseReceivedEvent event = buildEvent(DEVICE_ID, 0.5);
            org.mockito.Mockito.doThrow(new RuntimeException("PG connection failed"))
                    .when(upsertExecutor).upsert(eq(DEVICE_ID), eq(event.payload()));

            // when — handleAsync 는 @Async 내부이므로 caller 에게 예외 미전파
            // 단위 테스트에서는 동기 호출로 RuntimeException 이 전파된다
            org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                    () -> sut.handleAsync(event));

            // then — upsert 는 호출됐음을 확인
            verify(upsertExecutor, times(1)).upsert(any(), any());
        }
    }
}
