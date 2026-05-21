package kr.echoturtle.chatmedia.infrastructure.kafka.event;

import java.time.Instant;
import java.util.UUID;

/**
 * chat.message.posted.v1 Kafka 이벤트 페이로드.
 *
 * <p>ChatMediaEventPublisher 가 outbox 에 INSERT 할 때 사용하는 CloudEvents data 필드 레코드.</p>
 *
 * @param messageId      메시지 ID (UUIDv7 문자열)
 * @param raidId         레이드 ID
 * @param senderId       발신자 사용자 ID
 * @param senderNickname 발신자 닉네임 (전송 시점 스냅샷, null 허용)
 * @param content        메시지 본문
 * @param sentAt         전송 시각 (UTC Instant)
 * @since 2026-05-12
 */
public record ChatMessagePostedPayload(
        String messageId,
        UUID raidId,
        UUID senderId,
        String senderNickname,
        String content,
        Instant sentAt
) {
}
