package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Web Push 페이로드를 RFC 8291 plaintext JSON 으로 직렬화한다.
 *
 * <p>직렬화된 bytes 는 {@code ≤ 3993 octets} 제한을 만족해야 한다 (RFC 8291 §4 plaintext 한계).
 * icon/badge 는 FE-PUSH-001 issue 에서 dedicated asset 이 추가될 때까지 {@code /favicon.png} fallback 을 사용한다.</p>
 *
 * @since 2026-05-07
 */
@Component
@RequiredArgsConstructor
public class WebPushPayloadBuilder {

    /** RFC 8291 §4 plaintext 최대 크기 (octets). */
    static final int MAX_PAYLOAD_BYTES = 3993;

    private final ObjectMapper objectMapper;

    /**
     * 알림 생성 이벤트를 Web Push payload bytes 로 변환한다.
     *
     * @param event 알림 생성 이벤트 (title / body / type / notificationId / linkUrl)
     * @return RFC 8291 plaintext JSON bytes
     * @throws IllegalStateException JSON 직렬화 실패 시
     */
    public byte[] build(final NotificationCreatedEvent event) {
        final Map<String, Object> root = new LinkedHashMap<>();
        root.put("title", event.title());
        root.put("body", event.body());
        // FE-PUSH-001 — frontend/public 에 실존하는 asset (favicon.png) 을 icon/badge fallback 으로 사용한다.
        // FE-PUSH-001 issue 에서 dedicated asset 추가 시 아래 path 만 교체한다.
        root.put("icon", "/favicon.png");
        root.put("badge", "/favicon.png");

        final Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", event.type());
        data.put("notificationId", event.notificationId().toString());
        data.put("linkUrl", event.linkUrl());
        root.put("data", data);

        try {
            return this.objectMapper.writeValueAsBytes(root);
        } catch (final Exception ex) {
            throw new IllegalStateException("Web Push payload 직렬화 실패", ex);
        }
    }

    /**
     * payload bytes 가 RFC 8291 한계({@value #MAX_PAYLOAD_BYTES} octets) 를 초과하는지 반환한다.
     *
     * @param payload 검사 대상 bytes
     * @return 초과 시 true
     */
    public boolean isOverLimit(final byte[] payload) {
        return payload.length > MAX_PAYLOAD_BYTES;
    }
}
