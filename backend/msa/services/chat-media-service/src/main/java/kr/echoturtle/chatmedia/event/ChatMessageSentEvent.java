package kr.echoturtle.chatmedia.event;

import java.time.Instant;
import java.util.UUID;

/**
 * MongoDB 채팅 메시지 저장 완료 후 발행되는 애플리케이션 내부 이벤트.
 *
 * <p>{@link kr.echoturtle.chatmedia.application.ChatMessageService} 가 발행하고
 * {@link kr.echoturtle.chatmedia.infrastructure.websocket.WebSocketBroadcaster} 가 수신한다.
 * RDB 트랜잭션 커밋과 무관하게 즉시 발행되므로 {@code @TransactionalEventListener} 가 아닌
 * {@code @EventListener} 로 수신한다.</p>
 *
 * @param messageId              메시지 ID (UUIDv7 문자열)
 * @param raidId                 레이드 ID
 * @param senderId               발신자 사용자 ID
 * @param senderNickname         발신자 닉네임 (전송 시점 스냅샷, null 허용)
 * @param senderProfileImageUrl  발신자 프로필 이미지 URL (null 허용)
 * @param content                메시지 본문
 * @param sentAt                 전송 시각 (UTC Instant)
 * @since 2026-05-19
 */
public record ChatMessageSentEvent(
        String messageId,
        UUID raidId,
        UUID senderId,
        String senderNickname,
        String senderProfileImageUrl,
        String content,
        Instant sentAt
) {}
