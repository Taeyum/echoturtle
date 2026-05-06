package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.InvalidMqttPayloadException;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.error.InvalidReason;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.CommandAckMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.RobotPoseMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.RobotStatusMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.TrashDetectionMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.MqttTopicParser;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.UnsupportedMqttTopicException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.integration.support.MessageBuilder;
import org.springframework.messaging.Message;

import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MqttIotInboundAdapter 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MqttIotInboundAdapter")
class MqttIotInboundAdapterTest {

    @Mock
    private MqttTopicParser topicParser;
    @Mock
    private MqttPayloadDecoder payloadDecoder;
    @Mock
    private TrashDetectionMessageHandler trashDetectionHandler;
    @Mock
    private RobotPoseMessageHandler robotPoseHandler;
    @Mock
    private RobotStatusMessageHandler robotStatusHandler;
    @Mock
    private CommandAckMessageHandler commandAckHandler;

    private MqttIotInboundAdapter adapter;

    @BeforeEach
    void setUp() {
        this.adapter = new MqttIotInboundAdapter(
                topicParser, payloadDecoder,
                trashDetectionHandler, robotPoseHandler,
                robotStatusHandler, commandAckHandler
        );
    }

    private Message<byte[]> buildMessage(final String topic, final byte[] payload) {
        return MessageBuilder.withPayload(payload)
                .setHeader("mqtt_receivedTopic", topic)
                .build();
    }

    @Nested
    @DisplayName("route — topic 헤더 없음")
    class NoTopicHeader {

        @Test
        @DisplayName("mqtt_receivedTopic 헤더가 없으면 핸들러를 호출하지 않는다")
        void route_noTopicHeader_skipsAllHandlers() {
            // given
            final Message<byte[]> message = MessageBuilder.withPayload(new byte[0]).build();

            // when
            adapter.route(message);

            // then
            verify(topicParser, never()).parse(any());
        }
    }

    @Nested
    @DisplayName("route — topic 위반")
    class TopicViolation {

        @Test
        @DisplayName("UnsupportedMqttTopicException 발생 시 핸들러를 호출하지 않는다")
        void route_unsupportedTopic_skipsDecodeAndHandler() {
            // given
            final String topic = "invalid/topic";
            when(topicParser.parse(topic))
                    .thenThrow(new UnsupportedMqttTopicException(topic, "tier-count-not-4 actual=2"));

            // when
            adapter.route(buildMessage(topic, new byte[0]));

            // then
            verify(payloadDecoder, never()).decode(any(), any());
            verify(robotStatusHandler, never()).handle(any(), any());
        }
    }

    @Nested
    @DisplayName("route — payload 위반")
    class PayloadViolation {

        @Test
        @DisplayName("InvalidMqttPayloadException 발생 시 예외가 전파되지 않는다")
        void route_invalidPayload_suppressesException() {
            // given
            final String topic = "turtle/robot-001/status/in";
            final ParsedIotTopic parsed = new ParsedIotTopic("robot-001",
                    kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotTopicPurpose.STATUS, "in");
            when(topicParser.parse(topic)).thenReturn(parsed);
            when(payloadDecoder.decode(any(), eq(RobotStatusPayload.class)))
                    .thenThrow(new InvalidMqttPayloadException(InvalidReason.VALIDATION_FAILED, "state is blank"));

            // when — 예외 전파 없이 정상 종료해야 함
            adapter.route(buildMessage(topic, new byte[0]));

            // then
            verify(robotStatusHandler, never()).handle(any(), any());
        }
    }

    @Nested
    @DisplayName("route — 정상 경로")
    class HappyPath {

        @Test
        @DisplayName("status topic 의 정상 payload 는 RobotStatusMessageHandler 에 위임된다")
        void route_validStatusTopic_delegatesToStatusHandler() {
            // given
            final String topic = "turtle/robot-001/status/in";
            final ParsedIotTopic parsed = new ParsedIotTopic("robot-001",
                    kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotTopicPurpose.STATUS, "in");
            final RobotStatusPayload payload = new RobotStatusPayload(
                    "robot-001", "IDLE", 80, OffsetDateTime.now());
            when(topicParser.parse(topic)).thenReturn(parsed);
            when(payloadDecoder.decode(any(), eq(RobotStatusPayload.class))).thenReturn(payload);

            // when
            adapter.route(buildMessage(topic, "{}".getBytes()));

            // then
            verify(robotStatusHandler).handle(eq(parsed), eq(payload));
        }
    }
}
