package kr.echoturtle.notification.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Notification 도메인 단위 테스트.
 *
 * @since 2026-05-17
 */
@DisplayName("Notification 도메인 테스트")
class NotificationTest {

    private static final Instant FIXED_NOW_INSTANT = Instant.parse("2026-05-17T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW_INSTANT, ZoneOffset.UTC);
    private static final OffsetDateTime NOW = OffsetDateTime.ofInstant(FIXED_NOW_INSTANT, ZoneOffset.UTC);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static Notification buildNotification() {
        final ObjectNode payload = MAPPER.createObjectNode();
        payload.put("v", 1);
        return Notification.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "SYSTEM",
                "테스트 제목",
                "테스트 본문",
                null,
                payload,
                "dedup-key-001",
                NOW
        );
    }

    @Nested
    @DisplayName("create 팩토리")
    class Create {

        @Test
        @DisplayName("Happy: 정상 파라미터로 생성 시 초기 상태가 올바르다")
        void create_validParams_initialStateCorrect() {
            // when
            final Notification n = buildNotification();

            // then
            assertThat(n.isRead()).isFalse();
            assertThat(n.getReadAt()).isNull();
            assertThat(n.getVersion()).isEqualTo(0);
            assertThat(n.getCreatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("Happy: linkUrl 이 null 이어도 생성이 성공한다")
        void create_nullLinkUrl_succeeds() {
            // when & then (예외 없이 정상 종료)
            assertThat(buildNotification().getLinkUrl()).isNull();
        }

        @Test
        @DisplayName("Negative: title 이 null 이면 NPE 를 던진다")
        void create_nullTitle_throwsNpe() {
            final ObjectNode payload = MAPPER.createObjectNode();
            payload.put("v", 1);

            assertThatThrownBy(() -> Notification.create(
                    UUID.randomUUID(), UUID.randomUUID(), "SYSTEM", null,
                    "본문", null, payload, "key", NOW))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    @DisplayName("markRead 메서드")
    class MarkRead {

        @Test
        @DisplayName("Happy: 미읽음 알림을 markRead 하면 read=true, readAt 이 설정된다")
        void markRead_unreadNotification_marksAsRead() {
            // given
            final Notification n = buildNotification();

            // when
            n.markRead(FIXED_CLOCK);

            // then
            assertThat(n.isRead()).isTrue();
            assertThat(n.getReadAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("Edge: 이미 읽음 처리된 알림에 재호출해도 멱등하다")
        void markRead_alreadyRead_isIdempotent() {
            // given
            final Notification n = buildNotification();
            n.markRead(FIXED_CLOCK);

            final OffsetDateTime firstReadAt = n.getReadAt();

            // when — 다른 시각의 Clock 으로 재호출
            final Clock laterClock = Clock.fixed(
                    FIXED_NOW_INSTANT.plusSeconds(100), ZoneOffset.UTC);
            n.markRead(laterClock);

            // then — readAt 이 변경되지 않는다
            assertThat(n.getReadAt()).isEqualTo(firstReadAt);
        }

        @Test
        @DisplayName("Negative: clock 이 null 이면 NPE 를 던진다")
        void markRead_nullClock_throwsNpe() {
            // given
            final Notification n = buildNotification();

            // when & then
            assertThatThrownBy(() -> n.markRead(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
