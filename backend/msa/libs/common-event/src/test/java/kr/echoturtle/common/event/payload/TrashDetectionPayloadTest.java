package kr.echoturtle.common.event.payload;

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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TrashDetectionPayload} 단위 테스트 — 직렬화·역직렬화·Bean Validation·정합성 검증.
 *
 * @since 2026-05-17
 */
@DisplayName("TrashDetectionPayload")
class TrashDetectionPayloadTest {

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

    private static TrashDetectionPayload validPayload() {
        return new TrashDetectionPayload(
                "trash_20260517_0001",
                4,
                "plastic_bottle",
                new TrashDetectionPayload.PositionPayload("map", 1.0, 2.0, 0.0, "m"),
                new TrashDetectionPayload.SizePayload(0.1, 0.2, 0.3, "m"),
                "detected",
                "TURTLE-001",
                OffsetDateTime.of(2026, 5, 17, 10, 0, 0, 0, ZoneOffset.UTC),
                100,
                0.95,
                "https://example.com/image.jpg"
        );
    }

    private static final String VALID_JSON = """
            {
              "trash_id": "trash_20260517_0001",
              "class_id": 4,
              "class_name": "plastic_bottle",
              "position": {
                "frame_id": "map",
                "x": 1.0,
                "y": 2.0,
                "z": 0.0,
                "unit": "m"
              },
              "size": {
                "dx": 0.1,
                "dy": 0.2,
                "dz": 0.3,
                "unit": "m"
              },
              "status": "detected",
              "assigned_robot": "TURTLE-001",
              "observed_at": "2026-05-17T10:00:00Z",
              "time_offset_ms": 100,
              "confidence": 0.95,
              "image_url": "https://example.com/image.jpg"
            }
            """;

    // --------------- 직렬화 / 역직렬화 ---------------

    @Nested
    @DisplayName("JSON 역직렬화")
    class Deserialization {

        @Test
        @DisplayName("[Happy] 11 필드 JSON 을 모두 올바르게 역직렬화한다")
        void deserializesAllElevenFields() throws Exception {
            final TrashDetectionPayload payload = objectMapper.readValue(VALID_JSON, TrashDetectionPayload.class);

            assertThat(payload.trashId()).isEqualTo("trash_20260517_0001");
            assertThat(payload.classId()).isEqualTo(4);
            assertThat(payload.className()).isEqualTo("plastic_bottle");
            assertThat(payload.position().frameId()).isEqualTo("map");
            assertThat(payload.position().x()).isEqualTo(1.0);
            assertThat(payload.position().y()).isEqualTo(2.0);
            assertThat(payload.position().z()).isEqualTo(0.0);
            assertThat(payload.position().unit()).isEqualTo("m");
            assertThat(payload.size()).isNotNull();
            assertThat(payload.size().dx()).isEqualTo(0.1);
            assertThat(payload.status()).isEqualTo("detected");
            assertThat(payload.assignedRobot()).isEqualTo("TURTLE-001");
            assertThat(payload.observedAt()).isNotNull();
            assertThat(payload.timeOffsetMs()).isEqualTo(100);
            assertThat(payload.confidence()).isEqualTo(0.95);
            assertThat(payload.imageUrl()).isEqualTo("https://example.com/image.jpg");
        }

        @Test
        @DisplayName("[Edge] 선택 필드(size/assigned_robot/time_offset_ms/image_url/class_name) 가 없어도 역직렬화한다")
        void deserializesWithoutOptionalFields() throws Exception {
            final String minimalJson = """
                    {
                      "trash_id": "trash_20260517_0001",
                      "class_id": 0,
                      "position": {"frame_id": "map", "x": 0.0, "y": 0.0, "z": 0.0, "unit": "m"},
                      "status": "detected",
                      "observed_at": "2026-05-17T10:00:00Z",
                      "confidence": 0.5
                    }
                    """;

            final TrashDetectionPayload payload = objectMapper.readValue(minimalJson, TrashDetectionPayload.class);

            assertThat(payload.size()).isNull();
            assertThat(payload.assignedRobot()).isNull();
            assertThat(payload.timeOffsetMs()).isNull();
            assertThat(payload.imageUrl()).isNull();
            assertThat(payload.className()).isNull();
        }

        @Test
        @DisplayName("[Edge] @JsonIgnoreProperties 로 미지정 필드를 무시한다")
        void ignoresUnknownFields() throws Exception {
            final String jsonWithExtra = """
                    {
                      "trash_id": "trash_20260517_0001",
                      "class_id": 1,
                      "unknown_field": "value",
                      "position": {"frame_id": "map", "x": 0.0, "y": 0.0, "z": 0.0, "unit": "m"},
                      "status": "detected",
                      "observed_at": "2026-05-17T10:00:00Z",
                      "confidence": 0.7
                    }
                    """;

            assertThat(objectMapper.readValue(jsonWithExtra, TrashDetectionPayload.class)).isNotNull();
        }
    }

    @Nested
    @DisplayName("JSON 직렬화 round-trip")
    class Serialization {

        @Test
        @DisplayName("[Happy] 직렬화 후 재역직렬화 시 동등한 record 를 생성한다")
        void roundTripProducesEquivalentRecord() throws Exception {
            final TrashDetectionPayload original = validPayload();
            final String json = objectMapper.writeValueAsString(original);
            final TrashDetectionPayload restored = objectMapper.readValue(json, TrashDetectionPayload.class);

            assertThat(restored.trashId()).isEqualTo(original.trashId());
            assertThat(restored.classId()).isEqualTo(original.classId());
            assertThat(restored.className()).isEqualTo(original.className());
            assertThat(restored.confidence()).isEqualTo(original.confidence());
        }

        @Test
        @DisplayName("[Happy] 직렬화 결과에 snake_case 필드명이 포함된다")
        void serializedJsonContainsSnakeCaseKeys() throws Exception {
            final String json = objectMapper.writeValueAsString(validPayload());

            assertThat(json).contains("\"trash_id\"");
            assertThat(json).contains("\"class_id\"");
            assertThat(json).contains("\"class_name\"");
            assertThat(json).contains("\"observed_at\"");
            assertThat(json).contains("\"assigned_robot\"");
            assertThat(json).contains("\"time_offset_ms\"");
            assertThat(json).contains("\"image_url\"");
            assertThat(json).contains("\"frame_id\"");
        }
    }

    // --------------- Bean Validation ---------------

    @Nested
    @DisplayName("Bean Validation")
    class BeanValidation {

        @Test
        @DisplayName("[Happy] 유효한 payload 는 constraint violation 이 없다")
        void validPayloadHasNoViolations() {
            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(validPayload());
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("[Happy] trash_id = 'trash_0001' 은 유효한 regex 를 통과한다")
        void trashIdShortFormPassesRegex() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_0001", 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).noneMatch(v -> v.getPropertyPath().toString().contains("trashId"));
        }

        @Test
        @DisplayName("[Happy] trash_id = 'abc123' 은 유효한 regex 를 통과한다")
        void trashIdAlphanumericPassesRegex() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "abc123", 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).noneMatch(v -> v.getPropertyPath().toString().contains("trashId"));
        }

        @Test
        @DisplayName("[Happy] trash_id = 'test_xx' 는 유효한 regex 를 통과한다")
        void trashIdWithUnderscorePassesRegex() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "test_xx", 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).noneMatch(v -> v.getPropertyPath().toString().contains("trashId"));
        }

        @Test
        @DisplayName("[Negative] trash_id 가 65자 이면 @Size(max=64) violation 이 발생한다")
        void trashId65CharsCausesViolation() {
            final String longId = "a".repeat(65);
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    longId, 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("trashId"));
        }

        @Test
        @DisplayName("[Negative] trash_id 에 특수문자(!@#) 가 포함되면 Pattern violation 이 발생한다")
        void trashIdWithSpecialCharsCausesViolation() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "invalid!@#", 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("trashId"));
        }

        @Test
        @DisplayName("[Negative] classId 가 null 이면 violation 이 발생한다")
        void nullClassIdCausesViolation() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", null, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("classId"));
        }

        @Test
        @DisplayName("[Negative] classId = 9 (Max 초과) 이면 violation 이 발생한다")
        void classIdAboveMaxCausesViolation() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 9, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("classId"));
        }

        @Test
        @DisplayName("[Negative] confidence = 1.1 (DecimalMax 초과) 이면 violation 이 발생한다")
        void confidenceAboveMaxCausesViolation() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, 1.1, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("confidence"));
        }

        @Test
        @DisplayName("[Negative] confidence = -0.1 (DecimalMin 미만) 이면 violation 이 발생한다")
        void confidenceBelowMinCausesViolation() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null,
                    OffsetDateTime.now(), null, -0.1, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("confidence"));
        }

        @Test
        @DisplayName("[Negative] position 이 null 이면 violation 이 발생한다")
        void nullPositionCausesViolation() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 4, null,
                    null,
                    null, "detected", null,
                    OffsetDateTime.now(), null, 0.9, null
            );

            final Set<ConstraintViolation<TrashDetectionPayload>> violations = validator.validate(payload);
            assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().contains("position"));
        }
    }

    // --------------- class_id ↔ class_name 정합성 ---------------

    @Nested
    @DisplayName("validateClassNameConsistency")
    class ValidateClassNameConsistency {

        @Test
        @DisplayName("[Happy] class_name 이 null 이면 Valid 를 반환한다")
        void nullClassNameReturnsValid() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 4, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null, OffsetDateTime.now(), null, 0.9, null
            );

            final TrashDetectionValidationResult result = payload.validateClassNameConsistency();
            assertThat(result).isInstanceOf(TrashDetectionValidationResult.Valid.class);
        }

        @Test
        @DisplayName("[Happy] class_id 와 class_name 이 일치하면 Valid 를 반환한다")
        void matchingClassIdAndNameReturnsValid() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 4, "plastic_bottle",
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null, OffsetDateTime.now(), null, 0.9, null
            );

            final TrashDetectionValidationResult result = payload.validateClassNameConsistency();
            assertThat(result).isInstanceOf(TrashDetectionValidationResult.Valid.class);
            final TrashDetectionValidationResult.Valid valid = (TrashDetectionValidationResult.Valid) result;
            assertThat(valid.payload()).isSameAs(payload);
        }

        @Test
        @DisplayName("[Negative] class_name 이 blank 이면 CLASS_ID_NAME_MISMATCH Failure 를 반환한다")
        void blankClassNameReturnsFailure() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 4, "   ",
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null, OffsetDateTime.now(), null, 0.9, null
            );

            final TrashDetectionValidationResult result = payload.validateClassNameConsistency();
            assertThat(result).isInstanceOf(TrashDetectionValidationResult.Failure.class);
            final TrashDetectionValidationResult.Failure failure = (TrashDetectionValidationResult.Failure) result;
            assertThat(failure.error()).isEqualTo(ValidationError.CLASS_ID_NAME_MISMATCH);
        }

        @Test
        @DisplayName("[Negative] class_id 와 class_name 이 불일치하면 CLASS_ID_NAME_MISMATCH Failure 를 반환한다")
        void mismatchedClassIdAndNameReturnsFailure() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 4, "can",
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null, OffsetDateTime.now(), null, 0.9, null
            );

            final TrashDetectionValidationResult result = payload.validateClassNameConsistency();
            assertThat(result).isInstanceOf(TrashDetectionValidationResult.Failure.class);
            final TrashDetectionValidationResult.Failure failure = (TrashDetectionValidationResult.Failure) result;
            assertThat(failure.error()).isEqualTo(ValidationError.CLASS_ID_NAME_MISMATCH);
            assertThat(failure.message()).contains("class_name=can");
        }

        @Test
        @DisplayName("[Edge] class_name 이 null 이고 class_id 가 경계값 0 이면 Valid 를 반환한다")
        void nullClassNameWithMinBoundaryClassIdReturnsValid() {
            final TrashDetectionPayload payload = new TrashDetectionPayload(
                    "trash_20260517_0001", 0, null,
                    new TrashDetectionPayload.PositionPayload("map", 0.0, 0.0, 0.0, "m"),
                    null, "detected", null, OffsetDateTime.now(), null, 0.9, null
            );

            assertThat(payload.validateClassNameConsistency())
                    .isInstanceOf(TrashDetectionValidationResult.Valid.class);
        }
    }
}
