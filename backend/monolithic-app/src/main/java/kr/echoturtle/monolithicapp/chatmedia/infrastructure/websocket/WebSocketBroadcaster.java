package kr.echoturtle.monolithicapp.chatmedia.infrastructure.websocket;

import kr.echoturtle.monolithicapp.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.monolithicapp.chatmedia.event.ChatMessageSentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * {@link ChatMessageSentEvent}를 수신하여 STOMP 구독자에게 broadcast하는 컴포넌트.
 *
 * <p>broadcast는 at-most-once 의미론을 따른다.
 * 서버 재시작, 네트워크 단절 등으로 인한 메시지 누락 시
 * 클라이언트는 REST {@code GET /api/v1/chat/raids/{raidId}/messages}를 통해 backfill해야 한다.</p>
 *
 * <p>{@link kr.echoturtle.monolithicapp.chatmedia.application.ChatMessageService}는
 * RDB {@code @Transactional} 없이 이벤트를 발행하므로 AFTER_COMMIT 위상이 의미를 갖지 않는다.
 * 따라서 일반 {@code @EventListener}를 사용한다.
 * MongoDB 저장 완료 후 이벤트를 발행하는 방식으로 저장 실패 시 broadcast가 발생하지 않는다.</p>
 *
 * <p>broadcast는 외부 I/O이므로 이벤트 발행 스레드를 블로킹하지 않도록
 * {@code @Async}를 적용하여 별도 스레드에서 비동기 처리한다.</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    /**
     * 채팅 메시지 저장 완료 이벤트를 수신하여 해당 레이드의 STOMP 구독자에게 전송한다.
     *
     * <p>목적지: {@code /topic/raids/{raidId}/messages}.
     * RDB 트랜잭션 부재로 AFTER_COMMIT 의미가 없어 일반 {@code @EventListener}를 사용한다.
     * broadcast는 별도 스레드에서 비동기 처리된다.
     * 전송 실패는 로그로만 기록하며 이벤트를 재발행하지 않는다(at-most-once).
     * 클라이언트 재구독 시 누락 메시지는 REST backfill로 복구한다.</p>
     *
     * @param event MongoDB 저장 완료 후 발행된 채팅 메시지 이벤트
     */
    @Async
    @EventListener
    public void onChatMessageSent(final ChatMessageSentEvent event) {
        final String destination = "/topic/raids/" + event.raidId() + "/messages";
        final ChatMessageResponse payload = new ChatMessageResponse(
                event.messageId(),
                event.raidId(),
                event.senderId(),
                event.senderNickname(),
                event.senderProfileImageUrl(),
                event.content(),
                OffsetDateTime.ofInstant(event.sentAt(), ZoneOffset.UTC)
        );
        try {
            this.messagingTemplate.convertAndSend(destination, payload);
            log.debug("WebSocket broadcast 완료 — destination={}, messageId={}", destination, event.messageId());
        } catch (final Exception e) {
            log.warn("WebSocket broadcast 실패 (at-most-once, 누락 허용) — destination={}, messageId={}, error={}",
                    destination, event.messageId(), e.getMessage());
        }
    }
}
