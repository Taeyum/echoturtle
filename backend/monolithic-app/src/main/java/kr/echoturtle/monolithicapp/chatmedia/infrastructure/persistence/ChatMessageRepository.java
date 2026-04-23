package kr.echoturtle.monolithicapp.chatmedia.infrastructure.persistence;

import kr.echoturtle.monolithicapp.chatmedia.domain.ChatMessage;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.UUID;

/**
 * 채팅 메시지 MongoDB Repository.
 *
 * <p>hasNext 정확 판정을 위해 pageSize보다 1건 더 fetch(Top21)하는 커서 페이지네이션을 사용한다.
 * UUIDv7 ID 기반 {@code _id < cursor} 조건이 시간 역순과 일치한다.</p>
 *
 * @since 2026-04-23
 */
public interface ChatMessageRepository extends MongoRepository<ChatMessage, String> {

    /**
     * 지정된 레이드의 최신 메시지 21건을 ID 내림차순으로 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 최신 채팅 메시지 목록 (최대 21건)
     * @since 2026-04-23
     */
    List<ChatMessage> findTop21ByRaidIdOrderByIdDesc(UUID raidId);

    /**
     * 지정된 레이드에서 커서(ID) 이전의 메시지 21건을 ID 내림차순으로 조회한다.
     *
     * @param raidId 레이드 ID
     * @param cursor 마지막으로 수신한 메시지의 ID (UUIDv7 문자열)
     * @return 커서 이전 채팅 메시지 목록 (최대 21건)
     * @since 2026-04-23
     */
    List<ChatMessage> findTop21ByRaidIdAndIdLessThanOrderByIdDesc(UUID raidId, String cursor);
}
