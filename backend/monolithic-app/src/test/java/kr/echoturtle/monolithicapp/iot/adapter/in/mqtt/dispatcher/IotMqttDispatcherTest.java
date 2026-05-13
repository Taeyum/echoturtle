package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotTopicPurpose;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.event.inbound.MqttRobotPoseReceivedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveCommandAckUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotPoseUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotStatusUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveTrashDetectionUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * IotMqttDispatcher 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("IotMqttDispatcher")
class IotMqttDispatcherTest {

    @Mock
    private MqttPayloadDecoder decoder;
    @Mock
    private ReceiveTrashDetectionUseCase receiveTrashDetection;
    @Mock
    private ReceiveRobotPoseUseCase receiveRobotPose;
    @Mock
    private ReceiveRobotStatusUseCase receiveRobotStatus;
    @Mock
    private ReceiveCommandAckUseCase receiveCommandAck;

    private IotMqttDispatcher dispatcher;

    private static final String DEVICE_ID = "robot-rt-001";
    private static final byte[] EMPTY_BYTES = new byte[0];

    @BeforeEach
    void setUp() {
        this.dispatcher = new IotMqttDispatcher(
                decoder, receiveTrashDetection, receiveRobotPose, receiveRobotStatus, receiveCommandAck);
    }

    @Nested
    @DisplayName("Happy Path — 각 topic purpose 별 분기")
    class HappyPath {

        @Test
        @DisplayName("SENSOR topic 은 TrashDetectionPayload 를 디코딩하여 receiveTrashDetection.handle 을 호출한다")
        void dispatch_sensorPurpose_callsTrashDetectionService() {
            // given
            final ParsedIotTopic topic = new ParsedIotTopic(DEVICE_ID, IotTopicPurpose.SENSOR, "in");
            final TrashDetectionPayload payload = buildSensorPayload();
            when(decoder.decode(EMPTY_BYTES, TrashDetectionPayload.class)).thenReturn(payload);

            // when
            dispatcher.dispatch(topic, EMPTY_BYTES);

            // then
            verify(receiveTrashDetection).handle(DEVICE_ID, payload);
            verify(receiveRobotPose, never()).handleAsync(any());
            verify(receiveRobotStatus, never()).handle(any(), any());
            verify(receiveCommandAck, never()).handle(any(), any());
        }

        @Test
        @DisplayName("STATUS topic 은 RobotStatusPayload 를 디코딩하여 receiveRobotStatus.handle 을 호출한다")
        void dispatch_statusPurpose_callsRobotStatusService() {
            // given
            final ParsedIotTopic topic = new ParsedIotTopic(DEVICE_ID, IotTopicPurpose.STATUS, "in");
            final RobotStatusPayload payload = new RobotStatusPayload("robot-001", "IDLE", 80, OffsetDateTime.now());
            when(decoder.decode(EMPTY_BYTES, RobotStatusPayload.class)).thenReturn(payload);

            // when
            dispatcher.dispatch(topic, EMPTY_BYTES);

            // then
            verify(receiveRobotStatus).handle(DEVICE_ID, payload);
            verify(receiveTrashDetection, never()).handle(any(), any());
            verify(receiveRobotPose, never()).handleAsync(any());
            verify(receiveCommandAck, never()).handle(any(), any());
        }

        @Test
        @DisplayName("ACK topic 은 CommandAckPayload 를 디코딩하여 receiveCommandAck.handle 을 호출한다")
        void dispatch_ackPurpose_callsCommandAckService() {
            // given
            final ParsedIotTopic topic = new ParsedIotTopic(DEVICE_ID, IotTopicPurpose.ACK, "in");
            final CommandAckPayload payload = new CommandAckPayload(
                    "01950000-0000-7000-8000-000000000001", "robot-001",
                    "ACK", null, OffsetDateTime.now());
            when(decoder.decode(EMPTY_BYTES, CommandAckPayload.class)).thenReturn(payload);

            // when
            dispatcher.dispatch(topic, EMPTY_BYTES);

            // then
            verify(receiveCommandAck).handle(DEVICE_ID, payload);
            verify(receiveTrashDetection, never()).handle(any(), any());
            verify(receiveRobotPose, never()).handleAsync(any());
            verify(receiveRobotStatus, never()).handle(any(), any());
        }

        @Test
        @DisplayName("POSE topic 은 MqttRobotPoseReceivedEvent 를 발행하여 receiveRobotPose.handleAsync 를 호출한다")
        void dispatch_posePurpose_callsRobotPoseServiceAsync() {
            // given
            final ParsedIotTopic topic = new ParsedIotTopic(DEVICE_ID, IotTopicPurpose.POSE, "in");
            final RobotPosePayload payload = new RobotPosePayload(
                    "robot-001", "map", 1.0, 2.0, 0.0, 0.5, OffsetDateTime.now());
            when(decoder.decode(EMPTY_BYTES, RobotPosePayload.class)).thenReturn(payload);
            final ArgumentCaptor<MqttRobotPoseReceivedEvent> eventCaptor =
                    ArgumentCaptor.forClass(MqttRobotPoseReceivedEvent.class);

            // when
            dispatcher.dispatch(topic, EMPTY_BYTES);

            // then
            verify(receiveRobotPose).handleAsync(eventCaptor.capture());
            assertThat(eventCaptor.getValue().deviceId()).isEqualTo(DEVICE_ID);
            assertThat(eventCaptor.getValue().payload()).isEqualTo(payload);
            verify(receiveTrashDetection, never()).handle(any(), any());
            verify(receiveRobotStatus, never()).handle(any(), any());
            verify(receiveCommandAck, never()).handle(any(), any());
        }
    }

    @Nested
    @DisplayName("Edge Case — deviceId 전파")
    class EdgeCase {

        @Test
        @DisplayName("SENSOR topic 에서 deviceId 가 service 에 그대로 전달된다")
        void dispatch_sensorPurpose_passesDeviceIdToService() {
            // given
            final String customDeviceId = "special-device-999";
            final ParsedIotTopic topic = new ParsedIotTopic(customDeviceId, IotTopicPurpose.SENSOR, "in");
            final TrashDetectionPayload payload = buildSensorPayload();
            when(decoder.decode(EMPTY_BYTES, TrashDetectionPayload.class)).thenReturn(payload);

            // when
            dispatcher.dispatch(topic, EMPTY_BYTES);

            // then
            verify(receiveTrashDetection).handle(eq(customDeviceId), any());
        }
    }

    @Nested
    @DisplayName("Negative Test — 분기 격리")
    class NegativeTest {

        @Test
        @DisplayName("STATUS topic 수신 시 sensor/pose/ack service 는 호출되지 않는다")
        void dispatch_statusPurpose_onlyStatusServiceCalled() {
            // given
            final ParsedIotTopic topic = new ParsedIotTopic(DEVICE_ID, IotTopicPurpose.STATUS, "in");
            when(decoder.decode(EMPTY_BYTES, RobotStatusPayload.class))
                    .thenReturn(new RobotStatusPayload("robot-001", "MOVING", 60, OffsetDateTime.now()));

            // when
            dispatcher.dispatch(topic, EMPTY_BYTES);

            // then
            verify(receiveRobotStatus).handle(any(), any());
            verify(receiveTrashDetection, never()).handle(any(), any());
            verify(receiveRobotPose, never()).handleAsync(any());
            verify(receiveCommandAck, never()).handle(any(), any());
        }
    }

    private TrashDetectionPayload buildSensorPayload() {
        return new TrashDetectionPayload(
                "trash_20260506_0001",
                4,
                "plastic_bottle",
                new TrashDetectionPayload.PositionPayload("map", 1.0, 2.0, 0.0, "m"),
                null,
                "detected",
                null,
                OffsetDateTime.now(),
                null,
                0.91,
                null
        );
    }
}
