package kr.echoturtle.monolithicapp.chatmedia.application;

import kr.echoturtle.monolithicapp.chatmedia.api.dto.ChatMessageCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.monolithicapp.chatmedia.domain.ChatMessage;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.chatmedia.event.ChatMessageSentEvent;
import kr.echoturtle.monolithicapp.chatmedia.infrastructure.persistence.ChatMessageRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.application.RaidQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 채팅 메시지 애플리케이션 서비스.
 *
 * <p>레이드 채팅 메시지의 전송·조회를 담당한다.
 * MongoDB를 저장소로 사용하며, MongoDB 트랜잭션은 Spring @Transactional 범위 밖에서 처리된다.
 * 메시지 전송 후 {@link ChatMessageSentEvent}를 발행한다.</p>
 *
 * <p>레이드 존재 여부 검증은 engagement 도메인 내부 저장소를 직접 참조하지 않고
 * {@link RaidQueryService} ACL을 통해 수행한다 (cross-domain 의존 격리).</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final ChatMessageRepository chatMessageRepository;
    private final RaidQueryService raidQueryService;
    private final UserService userService;
    private final UuidV7Generator uuidV7Generator;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 채팅 메시지를 전송한다.
     *
     * <p>raidId 존재 여부를 검증한 뒤 발신자 정보를 조회하고, 메시지를 MongoDB에 저장한다.
     * 저장 완료 후 {@link ChatMessageSentEvent}를 발행한다(at-least-once).
     * 리스너는 동일 {@code messageId} 중복 수신에 대해 idempotent하게 구현해야 한다.</p>
     *
     * @param raidId   메시지를 전송할 레이드 ID
     * @param senderId 발신자 사용자 ID (SecurityContext에서 추출)
     * @param content  메시지 본문
     * @return 저장된 채팅 메시지 응답 DTO
     * @throws BusinessException 레이드 미존재 시 ({@link ChatErrorCode#CHAT_RAID_NOT_FOUND}), 발신자 미존재 시
     * @since 2026-04-23
     */
    public ChatMessageResponse send(final UUID raidId, final UUID senderId, final String content) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");
        Objects.requireNonNull(senderId, "senderId는 필수입니다");
        Objects.requireNonNull(content, "content는 필수입니다");

        validateRaidAllowsChat(raidId);

        final UserResponse sender = this.userService.findById(senderId);
        final String nickname = resolveNickname(sender);
        final String profileImageUrl = sender.profileImageUrl();

        final String messageId = this.uuidV7Generator.next().toString();
        final ChatMessage message = ChatMessage.create(messageId, raidId, senderId, nickname, content);
        final ChatMessage saved = this.chatMessageRepository.save(message);

        this.eventPublisher.publishEvent(new ChatMessageSentEvent(
                saved.getId(),
                saved.getRaidId(),
                saved.getSenderId(),
                saved.getSenderNickname(),
                profileImageUrl,
                saved.getContent(),
                saved.getSentAt()
        ));

        log.debug("채팅 메시지 전송 완료 — messageId={}, raidId={}, senderId={}", saved.getId(), raidId, senderId);
        return ChatMessageResponse.from(saved, profileImageUrl);
    }

    /**
     * 레이드의 채팅 메시지를 커서 페이지네이션으로 조회한다.
     *
     * <p>Repository에서 {@code fetchSize = limit + 1}건을 fetch하여
     * 다음 페이지 존재 여부를 판별한다. limit 범위 보정은 호출자(Controller)의
     * {@code @Min(1) @Max(100)} 검증 이후에도 방어적으로 적용된다.</p>
     *
     * @param raidId 조회할 레이드 ID
     * @param cursor 마지막으로 수신한 메시지의 ID (null이면 첫 페이지)
     * @param limit  한 페이지에 반환할 최대 메시지 수 (1~100)
     * @return 채팅 메시지 커서 페이지네이션 응답
     * @throws BusinessException 레이드 미존재 시 ({@link ChatErrorCode#CHAT_RAID_NOT_FOUND})
     * @since 2026-04-23
     */
    public ChatMessageCursorResponse listMessages(final UUID raidId, final String cursor, final int limit) {
        Objects.requireNonNull(raidId, "raidId는 필수입니다");

        validateRaidExists(raidId);

        final int pageSize = Math.min(Math.max(limit, 1), MAX_PAGE_SIZE);
        final int fetchSize = pageSize + 1;
        final Pageable pageable = Pageable.ofSize(fetchSize);

        final List<ChatMessage> rawMessages;
        if (cursor == null) {
            rawMessages = this.chatMessageRepository.findByRaidIdOrderByIdDesc(raidId, pageable);
        } else {
            rawMessages = this.chatMessageRepository.findByRaidIdAndIdLessThanOrderByIdDesc(raidId, cursor, pageable);
        }

        final List<ChatMessageResponse> responses = rawMessages.stream()
                .map(message -> ChatMessageResponse.from(
                        message,
                        this.userService.findById(message.getSenderId()).profileImageUrl()
                ))
                .toList();

        return ChatMessageCursorResponse.of(responses, pageSize);
    }

    /**
     * 레이드 존재 여부를 검증한다.
     *
     * <p>{@link RaidQueryService}를 통해 검증하여 engagement.infrastructure 직접 참조를 방지한다.</p>
     *
     * @param raidId 검증할 레이드 ID
     * @throws BusinessException 레이드 미존재 시 (CHAT_001)
     * @since 2026-04-23
     */
    private void validateRaidExists(final UUID raidId) {
        if (!this.raidQueryService.existsById(raidId)) {
            throw new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND);
        }
    }

    private void validateRaidAllowsChat(final UUID raidId) {
        final Raid raid = this.raidQueryService.findById(raidId)
                .orElseThrow(() -> new BusinessException(ChatErrorCode.CHAT_RAID_NOT_FOUND));
        if (!raid.canChatAt(OffsetDateTime.now())) {
            throw new BusinessException(ChatErrorCode.CHAT_RAID_NOT_ACTIVE);
        }
    }

    /**
     * 사용자 응답에서 닉네임을 추출한다.
     *
     * <p>nickname이 없는 경우(게스트 초기 상태 등) "알 수 없음"을 반환한다.</p>
     *
     * @param user 사용자 응답 DTO
     * @return 닉네임 (null이면 "알 수 없음")
     * @since 2026-04-23
     */
    private String resolveNickname(final UserResponse user) {
        if (user.nickname() == null || user.nickname().isBlank()) {
            return "알 수 없음";
        }
        return user.nickname();
    }
}
