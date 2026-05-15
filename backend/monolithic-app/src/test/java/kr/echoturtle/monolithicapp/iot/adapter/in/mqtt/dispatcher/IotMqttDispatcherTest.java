package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotDeviceType;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotTopicChannel;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.port.in.RecordIotEnvelopeUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * IotMqttDispatcher 단위 테스트.
 *
 * <p>파일럿 단계: envelope 디코드 → {@link RecordIotEnvelopeUseCase} 위임 한 경로만 검증.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("IotMqttDispatcher")
class IotMqttDispatcherTest {

    @Mock
    private MqttPayloadDecoder decoder;
    @Mock
    private RecordIotEnvelopeUseCase recordEnvelope;

    private IotMqttDispatcher dispatcher;

    private static final byte[] EMPTY_BYTES = new byte[0];

    @BeforeEach
    void setUp() {
        this.dispatcher = new IotMqttDispatcher(decoder, recordEnvelope);
    }

    @Test
    @DisplayName("envelope 디코드 후 recordEnvelope.record(topic, envelope) 를 정확히 한 번 호출한다")
    void dispatch_callsRecordOnce() {
        final ParsedIotTopic topic = new ParsedIotTopic(
                IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.EVENTS);
        final MqttEnvelope envelope = envelope("msg_001", "trash_detected");
        when(decoder.decode(EMPTY_BYTES, MqttEnvelope.class)).thenReturn(envelope);

        dispatcher.dispatch(topic, EMPTY_BYTES);

        final ArgumentCaptor<ParsedIotTopic> topicCaptor = ArgumentCaptor.forClass(ParsedIotTopic.class);
        final ArgumentCaptor<MqttEnvelope> envelopeCaptor = ArgumentCaptor.forClass(MqttEnvelope.class);
        verify(recordEnvelope, times(1)).record(topicCaptor.capture(), envelopeCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo(topic);
        assertThat(envelopeCaptor.getValue()).isEqualTo(envelope);
    }

    @Test
    @DisplayName("토픽 메타가 그대로 전파된다 — bins/events 채널")
    void dispatch_binEventsPassesTopicVerbatim() {
        when(decoder.decode(EMPTY_BYTES, MqttEnvelope.class))
                .thenReturn(envelope("msg_002", "bin_event"));

        final ParsedIotTopic topic = new ParsedIotTopic(
                IotDeviceType.BINS, "bin_001", IotTopicChannel.EVENTS);
        dispatcher.dispatch(topic, EMPTY_BYTES);

        verify(recordEnvelope).record(
                org.mockito.ArgumentMatchers.argThat(t ->
                        t.deviceType() == IotDeviceType.BINS
                                && "bin_001".equals(t.deviceId())
                                && t.channel() == IotTopicChannel.EVENTS),
                any());
    }

    @Test
    @DisplayName("호출이 두 번이면 record 도 두 번 호출된다")
    void dispatch_twiceCallsRecordTwice() {
        when(decoder.decode(any(), org.mockito.ArgumentMatchers.eq(MqttEnvelope.class)))
                .thenReturn(envelope("msg_003", "heartbeat"));

        final ParsedIotTopic topic = new ParsedIotTopic(
                IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.STATUS);
        dispatcher.dispatch(topic, EMPTY_BYTES);
        dispatcher.dispatch(topic, EMPTY_BYTES);

        verify(recordEnvelope, times(2)).record(any(), any());
    }

    private MqttEnvelope envelope(final String messageId, final String type) {
        final JsonNode data = new ObjectMapper().createObjectNode()
                .put("note", "test fixture for " + type);
        return new MqttEnvelope(messageId, type, OffsetDateTime.parse("2026-05-15T10:30:00+09:00"), data);
    }
}
