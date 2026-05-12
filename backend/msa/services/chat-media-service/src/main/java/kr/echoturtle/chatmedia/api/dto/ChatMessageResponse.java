package kr.echoturtle.chatmedia.api.dto;

import kr.echoturtle.chatmedia.domain.ChatMessage;

import java.time.Instant;
import java.util.UUID;

/**
 * 채팅 메시지 단건 응답 DTO.
 *
 * @param messageId      메시지 ID (UUIDv7 문자열)
 * @param raidId         레이드 ID
 * @param senderId       발신자 사용자 ID
 * @param senderNickname 발신자 닉네임 (전송 시점 스냅샷)
 * @param content        메시지 본문
 * @param sentAt         전송 시각 (UTC Instant)
 * @since 2026-05-12
 */
public record ChatMessageResponse(
        String messageId,
        UUID raidId,
        UUID senderId,
        String senderNickname,
        String content,
        Instant sentAt
) {

    /**
     * ChatMessage 도메인 객체로부터 ChatMessageResponse 를 생성한다.
     *
     * @param message ChatMessage 도메인 객체
     * @return 변환된 {@link ChatMessageResponse}
     */
    public static ChatMessageResponse from(final ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getRaidId(),
                message.getSenderId(),
                message.getSenderNickname(),
                message.getContent(),
                message.getSentAt()
        );
    }
}
