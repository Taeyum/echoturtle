package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.InvalidMqttPayloadException;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher.IotMqttDispatcher;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.error.InvalidReason;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotDeviceType;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotTopicChannel;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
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
    private IotMqttDispatcher dispatcher;

    private MqttIotInboundAdapter adapter;

    @BeforeEach
    void setUp() {
        this.adapter = new MqttIotInboundAdapter(topicParser, dispatcher);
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
        @DisplayName("mqtt_receivedTopic 헤더가 없으면 dispatcher 를 호출하지 않는다")
        void route_noTopicHeader_skipsDispatcher() {
            // given
            final Message<byte[]> message = MessageBuilder.withPayload(new byte[0]).build();

            // when
            adapter.route(message);

            // then
            verify(topicParser, never()).parse(any());
            verify(dispatcher, never()).dispatch(any(), any());
        }
    }

    @Nested
    @DisplayName("route — topic 위반")
    class TopicViolation {

        @Test
        @DisplayName("UnsupportedMqttTopicException 발생 시 dispatcher 를 호출하지 않는다")
        void route_unsupportedTopic_skipsDispatcher() {
            // given
            final String topic = "invalid/topic";
            when(topicParser.parse(topic))
                    .thenThrow(new UnsupportedMqttTopicException(topic, "tier-count-not-4 actual=2"));

            // when
            adapter.route(buildMessage(topic, new byte[0]));

            // then
            verify(dispatcher, never()).dispatch(any(), any());
        }
    }

    @Nested
    @DisplayName("route — payload 위반")
    class PayloadViolation {

        @Test
        @DisplayName("InvalidMqttPayloadException 발생 시 예외가 전파되지 않는다")
        void route_invalidPayload_suppressesException() {
            // given
            final String topic = "eco-turtle/robots/turtle_small_001/status";
            final ParsedIotTopic parsed = new ParsedIotTopic(
                    IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.STATUS);
            when(topicParser.parse(topic)).thenReturn(parsed);
            doThrow(new InvalidMqttPayloadException(InvalidReason.VALIDATION_FAILED, "state is blank"))
                    .when(dispatcher).dispatch(any(), any());

            // when — 예외 전파 없이 정상 종료해야 함
            adapter.route(buildMessage(topic, new byte[0]));

            // then — dispatcher 는 호출되었으나 예외가 전파되지 않음
            verify(dispatcher).dispatch(any(), any());
        }
    }

    @Nested
    @DisplayName("route — dispatch 예외 차단 (QoS 1 retry 방지)")
    class DispatchExceptionGuard {

        @Test
        @DisplayName("dispatch 에서 RuntimeException 발생 시 예외가 전파되지 않는다")
        void route_dispatchRuntimeException_doesNotPropagate() {
            // given
            final String topic = "eco-turtle/robots/turtle_small_001/status";
            final ParsedIotTopic parsed = new ParsedIotTopic(
                    IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.STATUS);
            when(topicParser.parse(topic)).thenReturn(parsed);
            doThrow(new RuntimeException("Mongo connection refused"))
                    .when(dispatcher).dispatch(any(), any());

            // when / then — QoS 1 재전송 루프 방지를 위해 예외가 caller 로 전파되지 않아야 함
            assertDoesNotThrow(() -> adapter.route(buildMessage(topic, new byte[0])));
        }

        @Test
        @DisplayName("dispatch 에서 IllegalStateException 발생 시에도 예외가 전파되지 않는다")
        void route_dispatchIllegalStateException_doesNotPropagate() {
            // given
            final String topic = "eco-turtle/robots/turtle_small_001/events";
            final ParsedIotTopic parsed = new ParsedIotTopic(
                    IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.EVENTS);
            when(topicParser.parse(topic)).thenReturn(parsed);
            doThrow(new IllegalStateException("unexpected state"))
                    .when(dispatcher).dispatch(any(), any());

            // when / then
            assertDoesNotThrow(() -> adapter.route(buildMessage(topic, new byte[0])));
            verify(dispatcher).dispatch(any(), any());
        }
    }

    @Nested
    @DisplayName("route — 정상 경로")
    class HappyPath {

        @Test
        @DisplayName("로봇 status 토픽 메시지는 dispatcher.dispatch() 를 호출한다")
        void route_robotStatusTopic_callsDispatcher() {
            // given
            final String topic = "eco-turtle/robots/turtle_small_001/status";
            final ParsedIotTopic parsed = new ParsedIotTopic(
                    IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.STATUS);
            final byte[] payloadBytes = "{}".getBytes();
            when(topicParser.parse(topic)).thenReturn(parsed);

            // when
            adapter.route(buildMessage(topic, payloadBytes));

            // then
            verify(dispatcher).dispatch(parsed, payloadBytes);
        }

        @Test
        @DisplayName("쓰레기통 events 토픽 메시지도 dispatcher.dispatch() 를 호출한다")
        void route_binEventsTopic_callsDispatcher() {
            // given
            final String topic = "eco-turtle/bins/bin_001/events";
            final ParsedIotTopic parsed = new ParsedIotTopic(
                    IotDeviceType.BINS, "bin_001", IotTopicChannel.EVENTS);
            final byte[] payloadBytes = "{}".getBytes();
            when(topicParser.parse(topic)).thenReturn(parsed);

            // when
            adapter.route(buildMessage(topic, payloadBytes));

            // then
            verify(dispatcher).dispatch(parsed, payloadBytes);
        }
    }
}
