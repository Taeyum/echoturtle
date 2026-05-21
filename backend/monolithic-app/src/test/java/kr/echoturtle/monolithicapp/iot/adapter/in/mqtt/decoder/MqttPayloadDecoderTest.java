package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.error.InvalidReason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MqttPayloadDecoder 단위 테스트.
 *
 * <p>Happy 1 + UNKNOWN_FIELD + MALFORMED_JSON + VALIDATION_FAILED 4 케이스.</p>
 */
@DisplayName("MqttPayloadDecoder")
class MqttPayloadDecoderTest {

    private MqttPayloadDecoder decoder;

    @BeforeEach
    void setUp() {
        final ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule());
        final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        this.decoder = new MqttPayloadDecoder(objectMapper, validator);
    }

    // -------------------------------------------------------------------------
    // Happy Path
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("정상 디코딩")
    class HappyPath {

        @Test
        @DisplayName("유효한 RobotStatusPayload JSON 을 올바르게 역직렬화한다")
        void decode_validJson_returnsPayload() {
            // given
            final String json = """
                    {
                      "robot_id": "robot-001",
                      "state": "IDLE",
                      "battery_pct": 80,
                      "observed_at": "2026-05-07T10:00:00+09:00"
                    }
                    """;

            // when
            final RobotStatusPayload result = decoder.decode(json.getBytes(), RobotStatusPayload.class);

            // then
            assertThat(result.robotId()).isEqualTo("robot-001");
            assertThat(result.state()).isEqualTo("IDLE");
            assertThat(result.batteryPct()).isEqualTo(80);
        }

        @Test
        @DisplayName("class_name 없는 sensor payload 는 class_id 기준으로 통과한다")
        void decode_sensorClassIdOnly_returnsPayload() {
            // given
            final String json = """
                    {
                      "trash_id": "trash_20260508_0001",
                      "class_id": 5,
                      "position": {
                        "frame_id": "map",
                        "x": 1.5,
                        "y": 2.3,
                        "z": 0.0,
                        "unit": "m"
                      },
                      "size": {
                        "dx": 0.08,
                        "dy": 0.08,
                        "dz": 0.12,
                        "unit": "m"
                      },
                      "status": "detected",
                      "assigned_robot": null,
                      "observed_at": "2026-05-08T12:00:00Z",
                      "confidence": 0.91
                    }
                    """;

            // when
            final TrashDetectionPayload result = decoder.decode(json.getBytes(), TrashDetectionPayload.class);

            // then
            assertThat(result.classId()).isEqualTo(5);
            assertThat(result.className()).isNull();
        }
    }

    // -------------------------------------------------------------------------
    // Negative — UNKNOWN_FIELD
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("미지원 필드 포함 시 UNKNOWN_FIELD 분류")
    class UnknownField {

        @Test
        @DisplayName("스키마에 없는 필드가 포함된 JSON 은 UNKNOWN_FIELD 예외를 던진다")
        void decode_unknownField_throwsUnknownFieldException() {
            // given
            final String json = """
                    {
                      "robot_id": "robot-001",
                      "state": "IDLE",
                      "battery_pct": 80,
                      "observed_at": "2026-05-07T10:00:00+09:00",
                      "extra_field": "should-not-exist"
                    }
                    """;

            // when / then
            assertThatThrownBy(() -> decoder.decode(json.getBytes(), RobotStatusPayload.class))
                    .isInstanceOf(InvalidMqttPayloadException.class)
                    .satisfies(ex -> assertThat(((InvalidMqttPayloadException) ex).getReason())
                            .isEqualTo(InvalidReason.UNKNOWN_FIELD));
        }
    }

    // -------------------------------------------------------------------------
    // Negative — MALFORMED_JSON
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("malformed JSON 시 MALFORMED_JSON 분류")
    class MalformedJson {

        @Test
        @DisplayName("파싱 불가능한 바이트는 MALFORMED_JSON 예외를 던진다")
        void decode_malformedJson_throwsMalformedJsonException() {
            // given
            final byte[] broken = "{ not valid json }".getBytes();

            // when / then
            assertThatThrownBy(() -> decoder.decode(broken, RobotStatusPayload.class))
                    .isInstanceOf(InvalidMqttPayloadException.class)
                    .satisfies(ex -> assertThat(((InvalidMqttPayloadException) ex).getReason())
                            .isEqualTo(InvalidReason.MALFORMED_JSON));
        }
    }

    // -------------------------------------------------------------------------
    // Negative — VALIDATION_FAILED
    // -------------------------------------------------------------------------

    @Nested
    @DisplayName("bean validation 실패 시 VALIDATION_FAILED 분류")
    class ValidationFailed {

        @Test
        @DisplayName("@NotBlank 위반(state 빈 문자열)은 VALIDATION_FAILED 예외를 던진다")
        void decode_blankState_throwsValidationFailedException() {
            // given — state 가 공백이므로 @NotBlank 위반
            final String json = """
                    {
                      "robot_id": "robot-001",
                      "state": "",
                      "battery_pct": 80,
                      "observed_at": "2026-05-07T10:00:00+09:00"
                    }
                    """;

            // when / then
            assertThatThrownBy(() -> decoder.decode(json.getBytes(), RobotStatusPayload.class))
                    .isInstanceOf(InvalidMqttPayloadException.class)
                    .satisfies(ex -> assertThat(((InvalidMqttPayloadException) ex).getReason())
                            .isEqualTo(InvalidReason.VALIDATION_FAILED));
        }

        @Test
        @DisplayName("battery_pct 가 범위 초과(101)이면 VALIDATION_FAILED 예외를 던진다")
        void decode_batteryOutOfRange_throwsValidationFailedException() {
            // given
            final String json = """
                    {
                      "robot_id": "robot-001",
                      "state": "IDLE",
                      "battery_pct": 101,
                      "observed_at": "2026-05-07T10:00:00+09:00"
                    }
                    """;

            // when / then
            assertThatThrownBy(() -> decoder.decode(json.getBytes(), RobotStatusPayload.class))
                    .isInstanceOf(InvalidMqttPayloadException.class)
                    .satisfies(ex -> assertThat(((InvalidMqttPayloadException) ex).getReason())
                            .isEqualTo(InvalidReason.VALIDATION_FAILED));
        }

        @Test
        @DisplayName("sensor class_id 가 mapping 범위를 벗어나면 VALIDATION_FAILED 예외를 던진다")
        void decode_sensorClassIdOutOfRange_throwsValidationFailedException() {
            // given
            final String json = """
                    {
                      "trash_id": "trash_20260508_0001",
                      "class_id": 99,
                      "position": {
                        "frame_id": "map",
                        "x": 1.5,
                        "y": 2.3,
                        "z": 0.0,
                        "unit": "m"
                      },
                      "status": "detected",
                      "observed_at": "2026-05-08T12:00:00Z",
                      "confidence": 0.91
                    }
                    """;

            // when / then
            assertThatThrownBy(() -> decoder.decode(json.getBytes(), TrashDetectionPayload.class))
                    .isInstanceOf(InvalidMqttPayloadException.class)
                    .satisfies(ex -> assertThat(((InvalidMqttPayloadException) ex).getReason())
                            .isEqualTo(InvalidReason.VALIDATION_FAILED));
        }

        @Test
        @DisplayName("sensor class_id 와 class_name 이 불일치하면 VALIDATION_FAILED 예외를 던진다")
        void decode_sensorClassNameMismatch_throwsValidationFailedException() {
            // given
            final String json = """
                    {
                      "trash_id": "trash_20260508_0001",
                      "class_id": 5,
                      "class_name": "plastic_bottle",
                      "position": {
                        "frame_id": "map",
                        "x": 1.5,
                        "y": 2.3,
                        "z": 0.0,
                        "unit": "m"
                      },
                      "status": "detected",
                      "observed_at": "2026-05-08T12:00:00Z",
                      "confidence": 0.91
                    }
                    """;

            // when / then
            assertThatThrownBy(() -> decoder.decode(json.getBytes(), TrashDetectionPayload.class))
                    .isInstanceOf(InvalidMqttPayloadException.class)
                    .satisfies(ex -> assertThat(((InvalidMqttPayloadException) ex).getReason())
                            .isEqualTo(InvalidReason.VALIDATION_FAILED));
        }
    }
}
