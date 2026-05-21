package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.adapter.TrashDetectedEnvelopeAdapter;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload.PositionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.TrashDetectionMessageHandler;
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
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * IotMqttDispatcher 단위 테스트.
 *
 * <p>raw 적재({@link RecordIotEnvelopeUseCase}) 는 type 무관 항상 호출되고,
 * 도메인 라우팅은 envelope.type 별 분기. 현재 trash_detected 만 활성화.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("IotMqttDispatcher")
class IotMqttDispatcherTest {

    @Mock
    private MqttPayloadDecoder decoder;
    @Mock
    private RecordIotEnvelopeUseCase recordEnvelope;
    @Mock
    private TrashDetectedEnvelopeAdapter trashDetectedAdapter;
    @Mock
    private TrashDetectionMessageHandler trashDetectionMessageHandler;

    private IotMqttDispatcher dispatcher;

    private static final byte[] EMPTY_BYTES = new byte[0];

    @BeforeEach
    void setUp() {
        this.dispatcher = new IotMqttDispatcher(
                decoder, recordEnvelope, trashDetectedAdapter, trashDetectionMessageHandler);
    }

    @Test
    @DisplayName("envelope 디코드 후 raw 적재(record)를 정확히 한 번 호출한다")
    void dispatch_callsRecordOnce() {
        final ParsedIotTopic topic = new ParsedIotTopic(
                IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.EVENTS);
        final MqttEnvelope envelope = envelope("msg_001", "heartbeat");
        when(decoder.decode(EMPTY_BYTES, MqttEnvelope.class)).thenReturn(envelope);

        dispatcher.dispatch(topic, EMPTY_BYTES);

        final ArgumentCaptor<ParsedIotTopic> topicCaptor = ArgumentCaptor.forClass(ParsedIotTopic.class);
        final ArgumentCaptor<MqttEnvelope> envelopeCaptor = ArgumentCaptor.forClass(MqttEnvelope.class);
        verify(recordEnvelope, times(1)).record(topicCaptor.capture(), envelopeCaptor.capture());

        assertThat(topicCaptor.getValue()).isEqualTo(topic);
        assertThat(envelopeCaptor.getValue()).isEqualTo(envelope);
    }

    @Test
    @DisplayName("trash_detected — raw 적재 후 어댑터 변환 + TrashDetectionMessageHandler 호출")
    void dispatch_trashDetected_callsHandler() {
        final ParsedIotTopic topic = new ParsedIotTopic(
                IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.EVENTS);
        final MqttEnvelope envelope = envelope("msg_td_001", "trash_detected");
        final TrashDetectionPayload payload = fixturePayload();
        when(decoder.decode(EMPTY_BYTES, MqttEnvelope.class)).thenReturn(envelope);
        when(trashDetectedAdapter.tryConvert(envelope)).thenReturn(Optional.of(payload));

        dispatcher.dispatch(topic, EMPTY_BYTES);

        verify(recordEnvelope, times(1)).record(topic, envelope);
        verify(trashDetectionMessageHandler, times(1)).handle(topic, payload);
    }

    @Test
    @DisplayName("trash_detected 어댑터가 empty 반환하면 핸들러 호출 안 함 — raw 적재는 됨")
    void dispatch_trashDetected_adapterEmpty_skipsHandler() {
        final ParsedIotTopic topic = new ParsedIotTopic(
                IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.EVENTS);
        final MqttEnvelope envelope = envelope("msg_td_002", "trash_detected");
        when(decoder.decode(EMPTY_BYTES, MqttEnvelope.class)).thenReturn(envelope);
        when(trashDetectedAdapter.tryConvert(envelope)).thenReturn(Optional.empty());

        dispatcher.dispatch(topic, EMPTY_BYTES);

        verify(recordEnvelope, times(1)).record(topic, envelope);
        verify(trashDetectionMessageHandler, never()).handle(any(), any());
    }

    @Test
    @DisplayName("trash_detected 외 type — raw 적재만, 핸들러/어댑터 호출 X")
    void dispatch_otherType_rawOnly() {
        final ParsedIotTopic topic = new ParsedIotTopic(
                IotDeviceType.ROBOTS, "turtle_small_001", IotTopicChannel.STATUS);
        final MqttEnvelope envelope = envelope("msg_hb_001", "heartbeat");
        when(decoder.decode(EMPTY_BYTES, MqttEnvelope.class)).thenReturn(envelope);

        dispatcher.dispatch(topic, EMPTY_BYTES);

        verify(recordEnvelope, times(1)).record(topic, envelope);
        verify(trashDetectedAdapter, never()).tryConvert(any());
        verify(trashDetectionMessageHandler, never()).handle(any(), any());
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
        final Map<String, Object> data = Map.of("note", "test fixture for " + type);
        return new MqttEnvelope(
                messageId, type,
                "turtle_small_001", "작은 거북이",
                null, null,
                OffsetDateTime.parse("2026-05-15T10:30:00+09:00"),
                data);
    }

    private TrashDetectionPayload fixturePayload() {
        return new TrashDetectionPayload(
                "trash_0001",
                0,
                "cigarette",
                new PositionPayload("map", 1.8, 3.9, 0.0, "m"),
                null,
                "detected",
                "turtle_small_001",
                OffsetDateTime.parse("2026-05-15T10:30:00+09:00"),
                null,
                0.92,
                "https://echoturtle.kr/api/v1/iot/media/binary?key=iot%2Ftrash%2Fturtle_small_001%2Fabc.jpg"
        );
    }
}
