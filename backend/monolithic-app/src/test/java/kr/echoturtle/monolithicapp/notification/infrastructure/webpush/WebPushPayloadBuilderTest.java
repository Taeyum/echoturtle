package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * WebPushPayloadBuilder 단위 테스트.
 *
 * <p>JSON 직렬화 구조 및 3993 bytes 한계 검증에 집중한다.</p>
 */
class WebPushPayloadBuilderTest {

    private static final UUID NOTIFICATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private WebPushPayloadBuilder builder;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper();
        this.builder = new WebPushPayloadBuilder(this.objectMapper);
    }

    private NotificationCreatedEvent raidEndEvent(final String title, final String body) {
        return new NotificationCreatedEvent(
                NOTIFICATION_ID, USER_ID,
                "RAID_END", title, body,
                "/raids/abc/result",
                null, OffsetDateTime.now(),
                "dedup-1", "trace-1"
        );
    }

    @Nested
    @DisplayName("정상 직렬화")
    class NormalSerialization {

        @Test
        @DisplayName("build 결과에 title / body / icon / badge / data 필드가 포함된다")
        void containsRequiredFields() throws Exception {
            final NotificationCreatedEvent event = raidEndEvent("레이드 종료", "획득 포인트: 100P");

            final byte[] payload = builder.build(event);

            @SuppressWarnings("unchecked")
            final Map<String, Object> json = objectMapper.readValue(payload, Map.class);
            assertThat(json).containsKey("title");
            assertThat(json).containsKey("body");
            assertThat(json).containsKey("icon");
            assertThat(json).containsKey("badge");
            assertThat(json).containsKey("data");
        }

        @Test
        @DisplayName("data 필드에 type / notificationId / linkUrl 이 포함된다")
        void containsDataFields() throws Exception {
            final NotificationCreatedEvent event = raidEndEvent("레이드 종료", "획득 포인트: 100P");

            final byte[] payload = builder.build(event);

            @SuppressWarnings("unchecked")
            final Map<String, Object> json = objectMapper.readValue(payload, Map.class);
            @SuppressWarnings("unchecked")
            final Map<String, Object> data = (Map<String, Object>) json.get("data");
            assertThat(data.get("type")).isEqualTo("RAID_END");
            assertThat(data.get("notificationId")).isEqualTo(NOTIFICATION_ID.toString());
            assertThat(data.get("linkUrl")).isEqualTo("/raids/abc/result");
        }

        @Test
        @DisplayName("icon 과 badge 는 /favicon.png fallback 으로 설정된다")
        void useFaviconAsFallback() throws Exception {
            final NotificationCreatedEvent event = raidEndEvent("제목", "본문");

            final byte[] payload = builder.build(event);

            @SuppressWarnings("unchecked")
            final Map<String, Object> json = objectMapper.readValue(payload, Map.class);
            assertThat(json.get("icon")).isEqualTo("/favicon.png");
            assertThat(json.get("badge")).isEqualTo("/favicon.png");
        }
    }

    @Nested
    @DisplayName("payload 크기 한계 검증")
    class PayloadLimitValidation {

        @Test
        @DisplayName("500 bytes 미만 정상 payload 는 한계 초과가 아님을 반환한다")
        void normalPayloadNotOverLimit() {
            final NotificationCreatedEvent event = raidEndEvent("레이드 종료", "획득 포인트: 100P");
            final byte[] payload = builder.build(event);

            assertThat(builder.isOverLimit(payload)).isFalse();
            assertThat(payload.length).isLessThan(WebPushPayloadBuilder.MAX_PAYLOAD_BYTES);
        }

        @Test
        @DisplayName("3993 bytes 를 초과하는 payload 는 한계 초과임을 반환한다")
        void oversizedPayloadIsOverLimit() {
            final byte[] oversized = new byte[WebPushPayloadBuilder.MAX_PAYLOAD_BYTES + 1];
            assertThat(builder.isOverLimit(oversized)).isTrue();
        }

        @Test
        @DisplayName("정확히 3993 bytes 인 payload 는 한계 초과가 아님을 반환한다")
        void exactLimitNotOverLimit() {
            final byte[] exact = new byte[WebPushPayloadBuilder.MAX_PAYLOAD_BYTES];
            assertThat(builder.isOverLimit(exact)).isFalse();
        }
    }
}
