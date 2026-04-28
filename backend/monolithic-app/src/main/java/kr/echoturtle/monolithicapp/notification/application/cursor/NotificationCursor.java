package kr.echoturtle.monolithicapp.notification.application.cursor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationQueryParameterException;

import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.UUID;

/**
 * 알림 목록 cursor — createdAt과 id를 기반으로 페이지 위치를 인코딩/디코딩한다.
 *
 * <p>인코딩: {@code {"createdAt":"...","id":"..."}}를 JSON 직렬화 후 Base64URL(no padding) 인코딩.</p>
 * <p>디코딩 시 잘못된 Base64 / 유효하지 않은 JSON / non-text JsonNode → {@link InvalidNotificationQueryParameterException}</p>
 *
 * @param createdAt cursor 기준 알림 생성 시각
 * @param id        cursor 기준 알림 ID
 * @since 2026-04-28
 */
public record NotificationCursor(OffsetDateTime createdAt, UUID id) {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .findAndRegisterModules();

    /**
     * cursor를 Base64URL(no padding) 인코딩 문자열로 변환한다.
     *
     * @param cursor 인코딩할 cursor
     * @return Base64URL 인코딩된 cursor 문자열
     * @since 2026-04-28
     */
    public static String encode(final NotificationCursor cursor) {
        try {
            final String json = MAPPER.writeValueAsString(
                    MAPPER.createObjectNode()
                            .put("createdAt", cursor.createdAt().toString())
                            .put("id", cursor.id().toString())
            );
            return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (final Exception e) {
            throw new IllegalStateException("cursor 인코딩에 실패했습니다", e);
        }
    }

    /**
     * Base64URL 인코딩 문자열을 cursor로 디코딩한다.
     *
     * @param encoded Base64URL 인코딩된 cursor 문자열
     * @return 디코딩된 NotificationCursor
     * @throws InvalidNotificationQueryParameterException 잘못된 입력, 변조, non-text JsonNode인 경우
     * @since 2026-04-28
     */
    public static NotificationCursor decode(final String encoded) {
        try {
            final byte[] bytes = Base64.getUrlDecoder().decode(encoded);
            final JsonNode node = MAPPER.readTree(bytes);
            final JsonNode createdAtNode = node.get("createdAt");
            final JsonNode idNode = node.get("id");
            if (createdAtNode == null || idNode == null
                    || !(createdAtNode instanceof TextNode)
                    || !(idNode instanceof TextNode)) {
                throw new InvalidNotificationQueryParameterException("cursor 필드가 누락되었거나 유효하지 않습니다");
            }
            final OffsetDateTime createdAt = OffsetDateTime.parse(createdAtNode.asText());
            final UUID id = UUID.fromString(idNode.asText());
            return new NotificationCursor(createdAt, id);
        } catch (final InvalidNotificationQueryParameterException e) {
            throw e;
        } catch (final Exception e) {
            throw new InvalidNotificationQueryParameterException(e);
        }
    }
}
