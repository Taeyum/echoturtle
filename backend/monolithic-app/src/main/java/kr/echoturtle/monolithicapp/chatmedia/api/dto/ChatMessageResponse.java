package kr.echoturtle.monolithicapp.chatmedia.api.dto;

import kr.echoturtle.monolithicapp.chatmedia.domain.ChatMessage;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * 채팅 메시지 단건 응답 DTO.
 *
 * @param messageId      메시지 ID (UUIDv7 문자열, 커서로 활용 가능)
 * @param raidId         레이드 ID
 * @param senderId       발신자 사용자 ID
 * @param senderNickname 발신자 닉네임
 * @param senderProfileImageUrl 발신자 프로필 이미지 URL 또는 data URL
 * @param content        메시지 본문
 * @param sentAt         전송 일시
 * @since 2026-04-23
 */
public record ChatMessageResponse(
        String messageId,
        UUID raidId,
        UUID senderId,
        String senderNickname,
        String senderProfileImageUrl,
        String content,
        OffsetDateTime sentAt
) {

    /**
     * {@link ChatMessage} 도메인 객체에서 응답 DTO를 생성한다.
     *
     * @param message 채팅 메시지 도메인 객체
     * @return 응답 DTO
     * @since 2026-04-23
     */
    public static ChatMessageResponse from(final ChatMessage message, final String senderProfileImageUrl) {
        return new ChatMessageResponse(
                message.getId(),
                message.getRaidId(),
                message.getSenderId(),
                message.getSenderNickname(),
                senderProfileImageUrl,
                message.getContent(),
                OffsetDateTime.ofInstant(message.getSentAt(), ZoneOffset.UTC)
        );
    }
}
