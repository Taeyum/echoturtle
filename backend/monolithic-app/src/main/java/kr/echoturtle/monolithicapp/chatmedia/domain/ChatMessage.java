package kr.echoturtle.monolithicapp.chatmedia.domain;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 채팅 메시지 MongoDB Document.
 *
 * <p>레이드(raidId)별 채팅 메시지를 저장한다.
 * ID는 UUIDv7 문자열로 시간 순서를 보존하여 커서 페이지네이션에 활용한다.</p>
 *
 * <p>인덱스: {@code (raidId ASC, _id DESC)} — 레이드별 최신 메시지 조회 최적화.</p>
 *
 * @since 2026-04-23
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Document(collection = "chat_messages")
@CompoundIndex(name = "raid_id_id_desc", def = "{'raidId': 1, '_id': -1}")
public class ChatMessage {

    @Id
    private String id;

    private UUID raidId;

    private UUID senderId;

    /** 발신자 표시 이름 — 전송 시점 스냅샷. */
    private String senderDisplayName;

    private String content;

    private OffsetDateTime sentAt;

    @Builder
    private ChatMessage(
            final String id,
            final UUID raidId,
            final UUID senderId,
            final String senderDisplayName,
            final String content,
            final OffsetDateTime sentAt
    ) {
        this.id = id;
        this.raidId = raidId;
        this.senderId = senderId;
        this.senderDisplayName = senderDisplayName;
        this.content = content;
        this.sentAt = sentAt;
    }

    /**
     * 채팅 메시지 도메인 객체를 생성한다.
     *
     * <p>sentAt은 현재 시각으로 자동 설정된다.</p>
     *
     * @param id                발급된 UUIDv7 문자열
     * @param raidId            레이드 ID
     * @param senderId          발신자 사용자 ID
     * @param senderDisplayName 발신자 표시 이름
     * @param content           메시지 본문
     * @return 생성된 ChatMessage 객체
     * @since 2026-04-23
     */
    public static ChatMessage create(
            final String id,
            final UUID raidId,
            final UUID senderId,
            final String senderDisplayName,
            final String content
    ) {
        return ChatMessage.builder()
                .id(id)
                .raidId(raidId)
                .senderId(senderId)
                .senderDisplayName(senderDisplayName)
                .content(content)
                .sentAt(OffsetDateTime.now())
                .build();
    }
}
