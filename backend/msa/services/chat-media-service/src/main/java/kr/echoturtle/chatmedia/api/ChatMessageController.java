package kr.echoturtle.chatmedia.api;

import jakarta.validation.Valid;
import kr.echoturtle.chatmedia.api.dto.ChatMessageCursorResponse;
import kr.echoturtle.chatmedia.api.dto.ChatMessageRequest;
import kr.echoturtle.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.chatmedia.api.dto.SendMessageRequest;
import kr.echoturtle.chatmedia.application.ChatMessageQueryService;
import kr.echoturtle.chatmedia.application.ChatMessageService;
import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.chatmedia.infrastructure.projection.NicknameFallbackResolver;
import kr.echoturtle.chatmedia.infrastructure.projection.UploaderProfileSnapshot;
import kr.echoturtle.chatmedia.infrastructure.projection.UserServiceInternalClient;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 채팅 메시지 REST 컨트롤러.
 *
 * <p>채팅 메시지 전송(USER 전용) 및 레이드별 cursor pagination 조회를 담당한다.
 * 메시지 전송 시 user-service 로부터 senderNickname 을 조회하여 non-null 을 보장한다.
 * WebSocket 채팅(/ws/chat)은 Phase 2 scope 이며 본 컨트롤러에서 다루지 않는다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatMessageController {

    private final ChatMessageService chatMessageService;
    private final ChatMessageQueryService chatMessageQueryService;
    private final UserServiceInternalClient userServiceInternalClient;

    /**
     * 레이드 경로 기반 채팅 메시지를 전송한다.
     *
     * <p>인증된 USER 만 전송 가능하다. 게스트 사용자는 CHAT_GUEST_NOT_ALLOWED 로 거부된다.
     * raidId 는 path parameter 로 전달되며 request body 에는 content 만 포함한다.
     * user-service 조회 실패 시 {@link NicknameFallbackResolver} 임시값을 적용하여 전송을 보장한다.</p>
     *
     * @param raidId       레이드 ID (path parameter)
     * @param req          메시지 요청 (content)
     * @param rawPrincipal SecurityContext principal
     * @return 201 Created + {@link ChatMessageResponse}
     * @throws BusinessException 게스트 사용자 요청 시 ({@link ChatMediaErrorCode#CHAT_GUEST_NOT_ALLOWED})
     * @since 2026-05-18
     */
    @PostMapping("/raids/{raidId}/messages")
    public ResponseEntity<ChatMessageResponse> sendByRaid(
            @PathVariable final UUID raidId,
            @Valid @RequestBody final SendMessageRequest req,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatMediaErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }

        final String senderNickname = resolveNickname(principal.userId());

        final ChatMessage message = this.chatMessageService.send(
                raidId,
                principal.userId(),
                senderNickname,
                req.content()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ChatMessageResponse.from(message));
    }

    /**
     * 채팅 메시지를 전송한다.
     *
     * <p>인증된 USER 만 전송 가능하다. 게스트 사용자는 CHAT_GUEST_NOT_ALLOWED 로 거부된다.
     * user-service 조회 실패 시 {@link NicknameFallbackResolver} 임시값을 적용하여 전송을 보장한다.</p>
     *
     * <p>본 endpoint 는 deprecated 되었다. {@code POST /api/v1/chat/raids/{raidId}/messages} 로
     * 마이그레이션할 것. 응답에 {@code Deprecation}, {@code Sunset}, {@code Link} 헤더가 포함된다.</p>
     *
     * @param req          메시지 요청 (raidId, content)
     * @param rawPrincipal SecurityContext principal
     * @return 201 Created + {@link ChatMessageResponse} (Deprecation/Sunset/Link 헤더 포함)
     * @throws BusinessException 게스트 사용자 요청 시 ({@link ChatMediaErrorCode#CHAT_GUEST_NOT_ALLOWED})
     * @since 2026-05-12
     * @deprecated {@code POST /api/v1/chat/raids/{raidId}/messages} 로 마이그레이션할 것.
     *             2026-08-18 이후 제거 예정.
     */
    @Deprecated(forRemoval = true)
    @PostMapping("/messages")
    public ResponseEntity<ChatMessageResponse> send(
            @Valid @RequestBody final ChatMessageRequest req,
            @AuthenticationPrincipal final Object rawPrincipal
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatMediaErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }

        final String senderNickname = resolveNickname(principal.userId());

        final ChatMessage message = this.chatMessageService.send(
                req.raidId(),
                principal.userId(),
                senderNickname,
                req.content()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Deprecation", "true")
                .header("Sunset", "Tue, 18 Aug 2026 00:00:00 GMT")
                .header("Link",
                        "</api/v1/chat/raids/" + req.raidId() + "/messages>; rel=\"successor-version\"")
                .body(ChatMessageResponse.from(message));
    }

    /**
     * 레이드의 채팅 메시지 목록을 cursor pagination 으로 조회한다.
     *
     * <p>각 메시지의 senderNickname 은 user-service batch lookup 으로 enrichment 된다.
     * 조회 실패 시 {@link NicknameFallbackResolver} 임시값으로 대체하여 응답을 보장한다.</p>
     *
     * @param raidId   레이드 ID
     * @param cursor   마지막으로 수신한 메시지 ID (null 이면 첫 페이지)
     * @param size     페이지 크기 (기본값 20)
     * @return 200 OK + {@link ChatMessageCursorResponse}
     * @since 2026-05-12
     */
    @GetMapping("/raids/{raidId}/messages")
    public ChatMessageCursorResponse listMessages(
            @PathVariable final UUID raidId,
            @RequestParam(required = false) final String cursor,
            @RequestParam(defaultValue = "20") final int size
    ) {
        final List<ChatMessageResponse> responses =
                this.chatMessageQueryService.listMessagesWithNicknames(raidId, cursor, size);
        return ChatMessageCursorResponse.of(responses, size);
    }

    /**
     * 단일 사용자의 닉네임을 user-service 에서 조회하고 fallback 을 적용한다.
     *
     * @param userId 조회할 사용자 ID
     * @return non-null 닉네임
     * @since 2026-05-19
     */
    private String resolveNickname(final UUID userId) {
        try {
            return this.userServiceInternalClient.findAllByIdIn(List.of(userId)).stream()
                    .filter(snap -> snap.userId().equals(userId))
                    .map(UploaderProfileSnapshot::nickname)
                    .findFirst()
                    .map(raw -> NicknameFallbackResolver.resolve(userId, raw))
                    .orElseGet(() -> NicknameFallbackResolver.resolve(userId, null));
        } catch (final RuntimeException e) {
            log.warn("user-service 닉네임 단건 조회 실패 — userId={}, fallback 적용", userId, e);
            return NicknameFallbackResolver.resolve(userId, null);
        }
    }
}
