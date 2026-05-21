package kr.echoturtle.monolithicapp.chatmedia.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 채팅 메시지 전송 완료 이벤트.
 *
 * <p>Mongo 저장 완료 후 발행되며, 저장은 리스너 예외 시에도 롤백되지 않는다.
 * 모든 리스너는 동일 {@code messageId} 중복 수신에 대해 idempotent하게 구현해야 한다.</p>
 *
 * @param messageId      저장된 메시지 ID (UUIDv7 문자열)
 * @param raidId         메시지가 속한 레이드 ID
 * @param senderId       발신자 사용자 ID
 * @param senderNickname 발신자 닉네임
 * @param senderProfileImageUrl 발신자 프로필 이미지 URL 또는 data URL
 * @param content        메시지 본문
 * @param sentAt         메시지 전송 일시
 * @since 2026-04-23
 */
public record ChatMessageSentEvent(
        String messageId,
        UUID raidId,
        UUID senderId,
        String senderNickname,
        String senderProfileImageUrl,
        String content,
        Instant sentAt
) {
}
