package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.event.ChatMessageSentEvent;
import kr.echoturtle.chatmedia.infrastructure.kafka.ChatMediaEventPublisher;
import kr.echoturtle.chatmedia.infrastructure.persistence.ChatMessageRepository;
import kr.echoturtle.common.domain.UuidV7Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 채팅 메시지 애플리케이션 서비스.
 *
 * <p>채팅 메시지 저장 및 cursor pagination 조회를 담당한다.
 * 쓰기 메서드({@link #send})는 JPA TransactionManager transaction 안에서 PG outbox INSERT 와 Mongo write 를 묶는다.
 * Mongo write 는 트랜잭션 보장 범위에 포함되지 않으며, PG outbox INSERT 의 MANDATORY 전파 정책을 충족하기 위해
 * 반드시 활성 JPA transaction 이 필요하다.</p>
 *
 * <p>MongoDB 저장 완료 후 {@link ChatMessageSentEvent} 를 발행하여
 * {@link kr.echoturtle.chatmedia.infrastructure.websocket.WebSocketBroadcaster} 가 STOMP broadcast 를 수행한다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChatMessageService {

    private final ChatMessageRepository chatMessageRepository;
    private final UuidV7Generator uuidV7Generator;
    private final ChatMediaEventPublisher eventPublisher;
    private final ApplicationEventPublisher applicationEventPublisher;

    /**
     * 채팅 메시지를 저장하고 저장된 ChatMessage 를 반환한다.
     *
     * <p>JPA transaction 안에서 Mongo write 와 PG outbox INSERT 가 순서대로 실행된다.
     * Mongo write 는 트랜잭션 보장 범위에 포함되지 않으나, outbox INSERT 는 JPA transaction 커밋과 동일한 transaction 에서 처리된다.</p>
     *
     * @param raidId         레이드 ID
     * @param senderId       발신자 사용자 ID
     * @param senderNickname 발신자 닉네임 (전송 시점 스냅샷)
     * @param content        메시지 본문 (1자 이상 500자 이하)
     * @return 저장된 {@link ChatMessage}
     * @throws IllegalArgumentException raidId, senderId, content 중 하나라도 null 인 경우
     * @throws org.springframework.transaction.IllegalTransactionStateException outbox publish 시 트랜잭션 없는 경우 (내부 오류)
     * @since 2026-05-12
     */
    @Transactional
    public ChatMessage send(
            final UUID raidId,
            final UUID senderId,
            final String senderNickname,
            final String content
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(senderId, "senderId는 필수입니다");
        Objects.requireNonNull(content, "content는 필수입니다");

        final String messageId = this.uuidV7Generator.next().toString();
        final ChatMessage message = ChatMessage.create(messageId, raidId, senderId, senderNickname, content);

        final ChatMessage saved = this.chatMessageRepository.save(message);
        this.eventPublisher.publishMessagePosted(saved);

        this.applicationEventPublisher.publishEvent(new ChatMessageSentEvent(
                saved.getId(),
                saved.getRaidId(),
                saved.getSenderId(),
                saved.getSenderNickname(),
                null,   // senderProfileImageUrl: user-profile 연동 전 null placeholder
                saved.getContent(),
                saved.getSentAt()
        ));

        log.debug("채팅 메시지 저장 + outbox 등록 + WS 이벤트 발행 — messageId={}, raidId={}", messageId, raidId);
        return saved;
    }

    /**
     * 레이드의 채팅 메시지 목록을 cursor pagination 으로 조회한다.
     *
     * <p>hasNext 판정을 위해 pageSize + 1 건을 fetch 한다.
     * cursor 가 null 이면 첫 페이지를 반환한다.</p>
     *
     * @param raidId   레이드 ID
     * @param cursor   마지막으로 수신한 메시지 ID (null 이면 첫 페이지)
     * @param pageSize 페이지 크기
     * @return 메시지 목록 (최대 pageSize + 1 건)
     * @throws NullPointerException raidId 가 null 인 경우
     * @since 2026-05-12
     */
    public List<ChatMessage> listMessages(
            final UUID raidId,
            final String cursor,
            final int pageSize
    ) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");

        final int fetchSize = pageSize + 1;
        final PageRequest pageable = PageRequest.ofSize(fetchSize);

        if (cursor == null) {
            return this.chatMessageRepository.findByRaidIdOrderByIdDesc(raidId, pageable);
        }
        return this.chatMessageRepository.findByRaidIdAndIdLessThanOrderByIdDesc(raidId, cursor, pageable);
    }
}
