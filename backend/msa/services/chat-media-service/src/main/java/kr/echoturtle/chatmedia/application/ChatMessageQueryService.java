package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.infrastructure.projection.NicknameFallbackResolver;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileSnapshot;
import kr.echoturtle.chatmedia.infrastructure.projection.UserServiceInternalClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 채팅 메시지 조회 애플리케이션 서비스.
 *
 * <p>cursor pagination 조회 결과에 발신자 닉네임을 enrichment 하여 반환한다.
 * user-service batch lookup 실패 시 {@link NicknameFallbackResolver} 로 임시 표시값을 채운다.</p>
 *
 * <p>{@code @Transactional} 은 없으며, MongoDB 조회와 user-service HTTP 호출을 트랜잭션 밖에서 수행한다.
 * HTTP 호출을 트랜잭션 안에 포함하면 커넥션을 불필요하게 점유하므로 의도적으로 분리한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChatMessageQueryService {

    private final ChatMessageService chatMessageService;
    private final UserServiceInternalClient userServiceInternalClient;

    /**
     * 레이드의 채팅 메시지 목록을 cursor pagination 으로 조회하고 닉네임을 enrichment 하여 반환한다.
     *
     * <p>메시지의 고유 senderId 를 수집하여 user-service batch lookup 으로 닉네임을 조회한다.
     * HTTP 호출 실패 시 경고 로그를 남기고 {@link NicknameFallbackResolver} 임시값을 적용한다.</p>
     *
     * @param raidId   레이드 ID
     * @param cursor   마지막으로 수신한 메시지 ID (null 이면 첫 페이지)
     * @param pageSize 페이지 크기
     * @return 닉네임이 enrichment 된 {@link ChatMessageResponse} 목록
     * @throws NullPointerException raidId 가 null 인 경우
     * @since 2026-05-19
     */
    public List<ChatMessageResponse> listMessagesWithNicknames(
            final UUID raidId,
            final String cursor,
            final int pageSize
    ) {
        final List<ChatMessage> messages = this.chatMessageService.listMessages(raidId, cursor, pageSize);

        if (messages.isEmpty()) {
            return List.of();
        }

        final Map<UUID, String> nicknameByUserId = fetchNicknameMap(messages);

        return messages.stream()
                .map(msg -> {
                    final String rawNickname = nicknameByUserId.get(msg.getSenderId());
                    final String resolved = NicknameFallbackResolver.resolve(msg.getSenderId(), rawNickname);
                    return new ChatMessageResponse(
                            msg.getId(),
                            msg.getRaidId(),
                            msg.getSenderId(),
                            resolved,
                            msg.getContent(),
                            msg.getSentAt()
                    );
                })
                .toList();
    }

    private Map<UUID, String> fetchNicknameMap(final List<ChatMessage> messages) {
        final List<UUID> senderIds = messages.stream()
                .map(ChatMessage::getSenderId)
                .distinct()
                .toList();

        try {
            return this.userServiceInternalClient.findAllByIdIn(senderIds).stream()
                    .collect(Collectors.toMap(
                            UploaderProfileSnapshot::userId,
                            snap -> snap.nickname() != null ? snap.nickname() : "",
                            (a, b) -> a
                    ));
        } catch (final RuntimeException e) {
            log.warn("user-service 닉네임 batch 조회 실패 — senderCount={}, fallback 적용", senderIds.size(), e);
            return Map.of();
        }
    }
}
