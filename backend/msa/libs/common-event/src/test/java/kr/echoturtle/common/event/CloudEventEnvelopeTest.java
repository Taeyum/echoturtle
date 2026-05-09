package kr.echoturtle.common.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link CloudEventEnvelope} 단위 테스트.
 *
 * <p>CloudEvents 1.0 명세 준수 여부(필수 필드, specversion 고정값), 팩토리 메서드,
 * JSON 직렬화/역직렬화, OffsetDateTime 포맷을 검증한다.</p>
 *
 * @since 2026-05-10
 */
@DisplayName("CloudEventEnvelope 단위 테스트")
class CloudEventEnvelopeTest {

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    // =========================================================
    // Happy Path (40%)
    // =========================================================

    @Nested
    @DisplayName("Happy Path — 정상 생성 및 직렬화")
    class HappyPath {

        @Test
        @DisplayName("of() 팩토리 메서드로 생성하면 모든 필드가 올바르게 설정된다")
        void of_setsAllFields_correctly() {
            // Given
            String id = "01937b4f-0000-7000-8000-000000000001";
            String source = "/turtle/user-service";
            String type = "user.promoted.v1";
            OffsetDateTime time = OffsetDateTime.of(2026, 5, 10, 12, 0, 0, 0, ZoneOffset.UTC);
            Object data = Map.of("userId", "test-user");

            // When
            CloudEventEnvelope envelope = CloudEventEnvelope.of(id, source, type, time, data);

            // Then
            assertThat(envelope.id()).isEqualTo(id);
            assertThat(envelope.source()).isEqualTo(source);
            assertThat(envelope.specversion()).isEqualTo("1.0");
            assertThat(envelope.type()).isEqualTo(type);
            assertThat(envelope.datacontenttype()).isEqualTo("application/json");
            assertThat(envelope.time()).isEqualTo(time);
            assertThat(envelope.data()).isEqualTo(data);
        }

        @Test
        @DisplayName("직렬화 후 역직렬화하면 specversion과 type이 보존된다")
        void serialize_thenDeserialize_preservesSpecversionAndType() throws Exception {
            // Given
            CloudEventEnvelope original = CloudEventEnvelope.of(
                    "test-id-001",
                    "/turtle/raid-service",
                    "raid.started",
                    OffsetDateTime.now(ZoneOffset.UTC),
                    "{}");

            // When
            String json = objectMapper.writeValueAsString(original);
            CloudEventEnvelope deserialized = objectMapper.readValue(json, CloudEventEnvelope.class);

            // Then
            assertThat(deserialized.specversion()).isEqualTo("1.0");
            assertThat(deserialized.type()).isEqualTo("raid.started");
            assertThat(deserialized.source()).isEqualTo("/turtle/raid-service");
        }

        @Test
        @DisplayName("직렬화된 JSON은 CloudEvents 핵심 필드를 포함한다")
        void serialized_json_containsCoreCloudEventsFields() throws Exception {
            // Given
            CloudEventEnvelope envelope = CloudEventEnvelope.of(
                    "envelope-json-test",
                    "/turtle/photo-service",
                    TurtleTopics.PHOTO_UPLOADED_V1,
                    OffsetDateTime.now(ZoneOffset.UTC),
                    "payload");

            // When
            String json = objectMapper.writeValueAsString(envelope);

            // Then
            assertThat(json).contains("\"id\"");
            assertThat(json).contains("\"source\"");
            assertThat(json).contains("\"specversion\"");
            assertThat(json).contains("\"type\"");
            assertThat(json).contains("\"time\"");
            assertThat(json).contains("\"data\"");
        }

        @Test
        @DisplayName("specversion 상수 SPEC_VERSION의 값은 '1.0'이다")
        void specVersionConstant_isOnePointZero() {
            assertThat(CloudEventEnvelope.SPEC_VERSION).isEqualTo("1.0");
        }

        @Test
        @DisplayName("datacontenttype 상수 DEFAULT_CONTENT_TYPE의 값은 'application/json'이다")
        void defaultContentTypeConstant_isApplicationJson() {
            assertThat(CloudEventEnvelope.DEFAULT_CONTENT_TYPE).isEqualTo("application/json");
        }
    }

    // =========================================================
    // Edge Case (30%)
    // =========================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("time에 KST(+09:00) OffsetDateTime을 설정하면 직렬화 후 오프셋이 보존된다")
        void time_withKstOffset_isPreservedAfterSerialization() throws Exception {
            // Given
            OffsetDateTime kst = OffsetDateTime.of(2026, 5, 10, 21, 0, 0, 0, ZoneOffset.ofHours(9));
            CloudEventEnvelope envelope = CloudEventEnvelope.of(
                    "kst-test", "/turtle/user-service", "user.created", kst, "{}");

            // When
            String json = objectMapper.writeValueAsString(envelope);

            // Then — KST 오프셋 "+09:00"이 JSON에 포함되어야 한다
            assertThat(json).contains("+09:00");
        }

        @Test
        @DisplayName("동일한 필드 값을 가진 두 레코드는 equals가 true이다")
        void twoEnvelopes_withSameFields_areEqual() {
            // Given
            OffsetDateTime time = OffsetDateTime.of(2026, 5, 10, 0, 0, 0, 0, ZoneOffset.UTC);
            CloudEventEnvelope first = CloudEventEnvelope.of("id1", "/turtle/svc", "type.v1", time, "data");
            CloudEventEnvelope second = CloudEventEnvelope.of("id1", "/turtle/svc", "type.v1", time, "data");

            // When / Then
            assertThat(first).isEqualTo(second);
        }

        @Test
        @DisplayName("레코드 컴포넌트의 accessors는 생성자에 전달한 값을 반환한다")
        void recordAccessors_returnConstructorValues() {
            // Given
            OffsetDateTime time = OffsetDateTime.now(ZoneOffset.UTC);
            CloudEventEnvelope envelope = new CloudEventEnvelope(
                    "id", "/src", "1.0", "type", "application/json", time, "data");

            // When / Then
            assertThat(envelope.id()).isEqualTo("id");
            assertThat(envelope.source()).isEqualTo("/src");
            assertThat(envelope.specversion()).isEqualTo("1.0");
            assertThat(envelope.type()).isEqualTo("type");
            assertThat(envelope.datacontenttype()).isEqualTo("application/json");
            assertThat(envelope.time()).isEqualTo(time);
            assertThat(envelope.data()).isEqualTo("data");
        }

        @Test
        @DisplayName("data 필드에 Map을 설정하면 직렬화 후 역직렬화 시 Map으로 복원된다")
        void data_withMap_deserializesAsMap() throws Exception {
            // Given
            Map<String, Object> nestedData = Map.of("key", "value");
            CloudEventEnvelope envelope = CloudEventEnvelope.of(
                    "nested-test", "/turtle/svc", "event.type",
                    OffsetDateTime.now(ZoneOffset.UTC), nestedData);

            // When
            String json = objectMapper.writeValueAsString(envelope);
            CloudEventEnvelope deserialized = objectMapper.readValue(json, CloudEventEnvelope.class);

            // Then
            assertThat(deserialized.data()).isInstanceOf(Map.class);
        }

        @Test
        @DisplayName("source가 /turtle/{service-name} 패턴을 따르는지 검증 가능하다")
        void source_followsTurtleUriPattern() {
            // Given
            String validSource = "/turtle/user-service";
            CloudEventEnvelope envelope = CloudEventEnvelope.of(
                    "source-test", validSource, "user.created",
                    OffsetDateTime.now(ZoneOffset.UTC), "{}");

            // When / Then
            assertThat(envelope.source()).startsWith("/turtle/");
        }
    }

    // =========================================================
    // Negative Test (30%)
    // =========================================================

    @Nested
    @DisplayName("Negative Test — 비정상 조건")
    class NegativeTest {

        @Test
        @DisplayName("of()로 생성된 봉투를 다른 specversion으로 새 인스턴스 생성 시 원본은 영향을 받지 않는다")
        void of_originalEnvelope_isUnaffectedByNewInstanceWithDifferentSpecversion() {
            // Given
            CloudEventEnvelope envelope = CloudEventEnvelope.of(
                    "immutable-test", "/turtle/svc", "type.v1",
                    OffsetDateTime.now(ZoneOffset.UTC), "{}");

            // When — 다른 specversion으로 새 인스턴스 생성
            CloudEventEnvelope tampered = new CloudEventEnvelope(
                    envelope.id(), envelope.source(), "0.3",
                    envelope.type(), envelope.datacontenttype(), envelope.time(), envelope.data());

            // Then — 원본은 영향받지 않는다 (record 불변성)
            assertThat(tampered.specversion()).isEqualTo("0.3");
            assertThat(envelope.specversion()).isEqualTo("1.0");
        }

        @Test
        @DisplayName("서로 다른 id를 가진 두 봉투는 equals가 false이다")
        void twoEnvelopes_withDifferentId_areNotEqual() {
            // Given
            OffsetDateTime time = OffsetDateTime.now(ZoneOffset.UTC);
            CloudEventEnvelope first = CloudEventEnvelope.of("id-001", "/turtle/svc", "type.v1", time, "data");
            CloudEventEnvelope second = CloudEventEnvelope.of("id-002", "/turtle/svc", "type.v1", time, "data");

            // When / Then
            assertThat(first).isNotEqualTo(second);
        }

        @Test
        @DisplayName("잘못된 JSON 역직렬화 시 예외가 발생한다")
        void deserialize_withInvalidJson_throwsException() {
            // Given
            String invalidJson = "{not-valid-json}";

            // When / Then
            assertThatThrownBy(() -> objectMapper.readValue(invalidJson, CloudEventEnvelope.class))
                    .isInstanceOf(Exception.class);
        }

        @Test
        @DisplayName("TurtleTopics 상수는 빈 문자열이 아니다")
        void turtleTopics_constantsAreNotEmpty() {
            // When / Then — 토픽 상수 중 하나라도 빈 값이면 설정 오류
            assertThat(TurtleTopics.USER_LIFECYCLE_V1).isNotEmpty();
            assertThat(TurtleTopics.RAID_LIFECYCLE_V1).isNotEmpty();
            assertThat(TurtleTopics.PHOTO_UPLOADED_V1).isNotEmpty();
            assertThat(TurtleTopics.TRASH_DETECTED_V1).isNotEmpty();
            assertThat(TurtleTopics.NOTIFICATION_CREATED_V1).isNotEmpty();
        }

        @Test
        @DisplayName("time 필드가 null이면 직렬화된 JSON에 null이 포함된다")
        void time_isNull_serializedAsNullInJson() throws Exception {
            // Given
            CloudEventEnvelope envelope = new CloudEventEnvelope(
                    "null-time-test", "/turtle/svc", "1.0", "type.v1",
                    "application/json", null, "{}");

            // When
            String json = objectMapper.writeValueAsString(envelope);

            // Then
            assertThat(json).contains("\"time\":null");
        }
    }
}
