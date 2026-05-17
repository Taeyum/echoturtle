package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.adapter;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TrashDetectedEnvelopeAdapter")
class TrashDetectedEnvelopeAdapterTest {

    private static final OffsetDateTime TIMESTAMP = OffsetDateTime.parse("2026-05-17T15:00:00+09:00");
    private final TrashDetectedEnvelopeAdapter sut = new TrashDetectedEnvelopeAdapter();

    @Test
    @DisplayName("정상 변환 — 명세 6.2 예시 그대로")
    void convert_happyPath() {
        final MqttEnvelope envelope = envelope(dataOf(
                "trash_id", "trash_0001",
                "plogging_id", "plogging_20260513_001",
                "trash_type", "CIGARETTE_BUTT",
                "cleaning_method", "SUCTION",
                "confidence", 0.92,
                "position", positionOf(1.8, 3.9, 0.0),
                "image_url", "https://echoturtle.kr/api/v1/iot/media/binary?key=iot%2Ftrash%2F.jpg"
        ));

        final Optional<TrashDetectionPayload> result = sut.tryConvert(envelope);

        assertThat(result).isPresent();
        final TrashDetectionPayload payload = result.get();
        assertThat(payload.trashId()).isEqualTo("trash_0001");
        assertThat(payload.classId()).isZero();
        assertThat(payload.className()).isEqualTo("cigarette");
        assertThat(payload.confidence()).isEqualTo(0.92);
        assertThat(payload.position().frameId()).isEqualTo("map");
        assertThat(payload.position().unit()).isEqualTo("m");
        assertThat(payload.position().x()).isEqualTo(1.8);
        assertThat(payload.position().y()).isEqualTo(3.9);
        assertThat(payload.position().z()).isEqualTo(0.0);
        assertThat(payload.status()).isEqualTo("detected");
        assertThat(payload.assignedRobot()).isEqualTo("turtle_small_001");
        assertThat(payload.observedAt()).isEqualTo(TIMESTAMP);
        assertThat(payload.imageUrl()).contains("api/v1/iot/media/binary");
        assertThat(payload.size()).isNull();
        assertThat(payload.timeOffsetMs()).isNull();
    }

    @Test
    @DisplayName("trash_type alias — PET_BOTTLE 도 PLASTIC_BOTTLE(4)로 매핑")
    void convert_petBottleAlias() {
        final MqttEnvelope envelope = envelope(dataOf(
                "trash_id", "trash_0002",
                "trash_type", "PET_BOTTLE",
                "confidence", 0.5,
                "position", positionOf(0.0, 0.0, 0.0)
        ));

        final TrashDetectionPayload p = sut.tryConvert(envelope).orElseThrow();
        assertThat(p.classId()).isEqualTo(4);
        assertThat(p.className()).isEqualTo("plastic_bottle");
    }

    @Test
    @DisplayName("image_url 없으면 null — 다른 필드는 정상")
    void convert_noImageUrl_returnsNull() {
        final MqttEnvelope envelope = envelope(dataOf(
                "trash_id", "trash_0003",
                "trash_type", "CAN",
                "confidence", 0.85,
                "position", positionOf(1.0, 2.0, 0.0)
        ));

        final TrashDetectionPayload p = sut.tryConvert(envelope).orElseThrow();
        assertThat(p.imageUrl()).isNull();
        assertThat(p.classId()).isEqualTo(5);
    }

    @Test
    @DisplayName("미지원 trash_type — empty 반환 (raw 적재로만 보존)")
    void convert_unsupportedTrashType_returnsEmpty() {
        final MqttEnvelope envelope = envelope(dataOf(
                "trash_id", "trash_0004",
                "trash_type", "UNKNOWN_FANTASY_TYPE",
                "confidence", 0.5,
                "position", positionOf(0.0, 0.0, 0.0)
        ));

        assertThat(sut.tryConvert(envelope)).isEmpty();
    }

    @Test
    @DisplayName("필수 필드 trash_id 누락 — empty 반환")
    void convert_missingTrashId_returnsEmpty() {
        final MqttEnvelope envelope = envelope(dataOf(
                "trash_type", "CIGARETTE_BUTT",
                "confidence", 0.5,
                "position", positionOf(0.0, 0.0, 0.0)
        ));

        assertThat(sut.tryConvert(envelope)).isEmpty();
    }

    @Test
    @DisplayName("position 누락 — empty")
    void convert_missingPosition_returnsEmpty() {
        final MqttEnvelope envelope = envelope(dataOf(
                "trash_id", "trash_0005",
                "trash_type", "CAN",
                "confidence", 0.5
        ));

        assertThat(sut.tryConvert(envelope)).isEmpty();
    }

    @Test
    @DisplayName("position.x 가 숫자 아니면 empty")
    void convert_invalidPosition_returnsEmpty() {
        final Map<String, Object> badPosition = new LinkedHashMap<>();
        badPosition.put("x", "not_a_number");
        badPosition.put("y", 1.0);
        badPosition.put("z", 0.0);

        final MqttEnvelope envelope = envelope(dataOf(
                "trash_id", "trash_0006",
                "trash_type", "CAN",
                "confidence", 0.5,
                "position", badPosition
        ));

        assertThat(sut.tryConvert(envelope)).isEmpty();
    }

    @Test
    @DisplayName("data 가 null 이면 empty")
    void convert_nullData_returnsEmpty() {
        final MqttEnvelope envelope = new MqttEnvelope(
                "msg_xx", "trash_detected",
                "turtle_x", "x",
                null, null,
                TIMESTAMP,
                null
        );

        assertThat(sut.tryConvert(envelope)).isEmpty();
    }

    // ----- 헬퍼 -----

    private MqttEnvelope envelope(final Map<String, Object> data) {
        return new MqttEnvelope(
                "msg_test_001",
                "trash_detected",
                "turtle_small_001",
                "작은 거북이",
                null,
                null,
                TIMESTAMP,
                data
        );
    }

    private static Map<String, Object> dataOf(final Object... kv) {
        final Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static Map<String, Object> positionOf(final double x, final double y, final double z) {
        final Map<String, Object> m = new HashMap<>();
        m.put("x", x);
        m.put("y", y);
        m.put("z", z);
        return m;
    }
}
