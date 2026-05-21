package kr.echoturtle.common.event.envelope;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link MqttEnvelope} 단위 테스트 — envelope 레벨 필드 직렬화·역직렬화·Bean Validation.
 *
 * @since 2026-05-17
 */
@DisplayName("MqttEnvelope")
class MqttEnvelopeTest {

    private static ObjectMapper objectMapper;
    private static Validator validator;

    @BeforeAll
    static void setUpAll() {
        objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            validator = factory.getValidator();
        }
    }

    // --------------- 테스트 픽스처 ---------------

    private static MqttEnvelope fullEnvelope() {
        return new MqttEnvelope(
                "msg_20260517_000001",
                "trash_detected",
                "turtle_small_001",
                "작은 거북이",
                "bin_001",
                "cmd_001",
                OffsetDateTime.of(2026, 5, 17, 10, 0, 0, 0, ZoneOffset.UTC),
                Map.of("trash_id", "trash_0001")
        );
    }

    private static final String FULL_JSON = """
            {
              "message_id": "msg_20260517_000001",
              "type": "trash_detected",
              "robot_id": "turtle_small_001",
              "robot_name": "작은 거북이",
              "bin_id": "bin_001",
              "command_id": "cmd_001",
              "timestamp": "2026-05-17T10:00:00Z",
              "data": { "trash_id": "trash_0001" }
            }
            """;

    // --------------- Happy Path ---------------

    @Nested
    @DisplayName("JSON 역직렬화")
    class Deserialization {

        @Test
        @DisplayName("[Happy] 8 필드 전체 JSON 을 올바르게 역직렬화한다")
        void deserializesAllEightFields() throws Exception {
            final MqttEnvelope envelope = objectMapper.readValue(FULL_JSON, MqttEnvelope.class);

            assertThat(envelope.messageId()).isEqualTo("msg_20260517_000001");
            assertThat(envelope.type()).isEqualTo("trash_detected");
            assertThat(envelope.robotId()).isEqualTo("turtle_small_001");
            assertThat(envelope.robotName()).isEqualTo("작은 거북이");
            assertThat(envelope.binId()).isEqualTo("bin_001");
            assertThat(envelope.commandId()).isEqualTo("cmd_001");
            assertThat(envelope.timestamp()).isNotNull();
            assertThat(envelope.data()).isNotNull();
        }

        @Test
        @DisplayName("[Happy] robot_id snake_case 필드가 robotId 로 매핑된다")
        void robotIdSnakeCaseMapsToRobotId() throws Exception {
            final MqttEnvelope envelope = objectMapper.readValue(FULL_JSON, MqttEnvelope.class);

            assertThat(envelope.robotId()).isEqualTo("turtle_small_001");
        }

        @Test
        @DisplayName("[Happy] robot_name snake_case 필드가 robotName 으로 매핑된다")
        void robotNameSnakeCaseMapsToRobotName() throws Exception {
            final MqttEnvelope envelope = objectMapper.readValue(FULL_JSON, MqttEnvelope.class);

            assertThat(envelope.robotName()).isEqualTo("작은 거북이");
        }

        @Test
        @DisplayName("[Happy] bin_id snake_case 필드가 binId 로 매핑된다")
        void binIdSnakeCaseMapsToBinId() throws Exception {
            final MqttEnvelope envelope = objectMapper.readValue(FULL_JSON, MqttEnvelope.class);

            assertThat(envelope.binId()).isEqualTo("bin_001");
        }

        @Test
        @DisplayName("[Happy] command_id snake_case 필드가 commandId 로 매핑된다")
        void commandIdSnakeCaseMapsToCommandId() throws Exception {
            final MqttEnvelope envelope = objectMapper.readValue(FULL_JSON, MqttEnvelope.class);

            assertThat(envelope.commandId()).isEqualTo("cmd_001");
        }

        @Test
        @DisplayName("[Edge] 선택 필드(robot_id/robot_name/bin_id/command_id) 가 없어도 역직렬화한다")
        void deserializesWithoutOptionalIdentifierFields() throws Exception {
            final String minimalJson = """
                    {
                      "message_id": "msg_20260517_000002",
                      "type": "robot_status",
                      "timestamp": "2026-05-17T10:00:00Z",
                      "data": {}
                    }
                    """;

            final MqttEnvelope envelope = objectMapper.readValue(minimalJson, MqttEnvelope.class);

            assertThat(envelope.robotId()).isNull();
            assertThat(envelope.robotName()).isNull();
            assertThat(envelope.binId()).isNull();
            assertThat(envelope.commandId()).isNull();
        }

        @Test
        @DisplayName("[Edge] @JsonIgnoreProperties 로 미지정 필드를 무시한다")
        void ignoresUnknownFields() throws Exception {
            final String jsonWithExtra = """
                    {
                      "message_id": "msg_20260517_000003",
                      "type": "heartbeat",
                      "unknown_field": "some_value",
                      "timestamp": "2026-05-17T10:00:00Z",
                      "data": {}
                    }
                    """;

            assertThat(objectMapper.readValue(jsonWithExtra, MqttEnvelope.class)).isNotNull();
        }
    }

    @Nested
    @DisplayName("JSON 직렬화")
    class Serialization {

        @Test
        @DisplayName("[Happy] 직렬화 결과에 snake_case 키(robot_id/robot_name/bin_id/command_id)가 포함된다")
        void serializedJsonContainsSnakeCaseIdentifierKeys() throws Exception {
            final String json = objectMapper.writeValueAsString(fullEnvelope());

            assertThat(json).contains("\"message_id\"");
            assertThat(json).contains("\"robot_id\"");
            assertThat(json).contains("\"robot_name\"");
            assertThat(json).contains("\"bin_id\"");
            assertThat(json).contains("\"command_id\"");
        }

        @Test
        @DisplayName("[Happy] 직렬화 후 재역직렬화 시 동등한 record 를 생성한다")
        void roundTripProducesEquivalentRecord() throws Exception {
            final MqttEnvelope original = fullEnvelope();
            final String json = objectMapper.writeValueAsString(original);
            final MqttEnvelope restored = objectMapper.readValue(json, MqttEnvelope.class);

            assertThat(restored.messageId()).isEqualTo(original.messageId());
            assertThat(restored.type()).isEqualTo(original.type());
            assertThat(restored.robotId()).isEqualTo(original.robotId());
            assertThat(restored.robotName()).isEqualTo(original.robotName());
            assertThat(restored.binId()).isEqualTo(original.binId());
            assertThat(restored.commandId()).isEqualTo(original.commandId());
        }
    }

    // --------------- Bean Validation ---------------

    @Nested
    @DisplayName("Bean Validation")
    class BeanValidation {

        @Test
        @DisplayName("[Happy] 필수 필드가 모두 채워진 envelope 는 violation 이 없다")
        void validEnvelopeHasNoViolations() {
            final Set<ConstraintViolation<MqttEnvelope>> violations = validator.validate(fullEnvelope());
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("[Negative] messageId 가 blank 이면 violation 이 발생한다")
        void blankMessageIdCausesViolation() {
            final MqttEnvelope envelope = new MqttEnvelope(
                    "", "trash_detected",
                    "turtle_001", null, null, null,
                    OffsetDateTime.now(ZoneOffset.UTC),
                    Map.of()
            );

            final Set<ConstraintViolation<MqttEnvelope>> violations = validator.validate(envelope);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("messageId"));
        }

        @Test
        @DisplayName("[Negative] type 이 null 이면 violation 이 발생한다")
        void nullTypeCausesViolation() {
            final MqttEnvelope envelope = new MqttEnvelope(
                    "msg_001", null,
                    null, null, null, null,
                    OffsetDateTime.now(ZoneOffset.UTC),
                    Map.of()
            );

            final Set<ConstraintViolation<MqttEnvelope>> violations = validator.validate(envelope);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("type"));
        }

        @Test
        @DisplayName("[Negative] timestamp 가 null 이면 violation 이 발생한다")
        void nullTimestampCausesViolation() {
            final MqttEnvelope envelope = new MqttEnvelope(
                    "msg_001", "trash_detected",
                    null, null, null, null,
                    null,
                    Map.of()
            );

            final Set<ConstraintViolation<MqttEnvelope>> violations = validator.validate(envelope);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("timestamp"));
        }
    }
}
