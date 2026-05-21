package kr.echoturtle.monolithicapp.chatmedia.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kr.echoturtle.monolithicapp.chatmedia.api.dto.ChatMessageCursorResponse;
import kr.echoturtle.monolithicapp.chatmedia.api.dto.ChatMessageResponse;
import kr.echoturtle.monolithicapp.chatmedia.api.dto.SendMessageRequest;
import kr.echoturtle.monolithicapp.chatmedia.application.ChatMessageService;
import kr.echoturtle.monolithicapp.chatmedia.error.ChatErrorCode;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 채팅 메시지 REST Controller.
 *
 * <p>GET은 공개 조회(permitAll), POST는 JWT 인증 사용자 전용이다.
 * {@code @AuthenticationPrincipal Object} 후 instanceof 분기로 ClassCastException을 회피하며,
 * 게스트 principal 접근 시 {@link ChatErrorCode#CHAT_GUEST_NOT_ALLOWED}(403)를 반환한다.</p>
 *
 * @since 2026-04-23
 */
@Validated
@RestController
@RequestMapping("/api/v1/chat/raids/{raidId}/messages")
@RequiredArgsConstructor
public class ChatMessageController {

    private final ChatMessageService chatMessageService;

    /**
     * 레이드 채팅 메시지 목록을 커서 페이지네이션으로 조회한다.
     *
     * @param raidId 레이드 ID
     * @param cursor 커서 (마지막으로 수신한 메시지 ID, 옵션)
     * @param limit  한 페이지에 반환할 최대 메시지 수 (1~100, 기본값 20)
     * @return 채팅 메시지 커서 페이지네이션 응답 (200 OK)
     * @since 2026-04-23
     */
    @GetMapping
    public ResponseEntity<ChatMessageCursorResponse> listMessages(
            @PathVariable final UUID raidId,
            @RequestParam(required = false) final String cursor,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) final int limit
    ) {
        final ChatMessageCursorResponse response = this.chatMessageService.listMessages(raidId, cursor, limit);
        return ResponseEntity.ok(response);
    }

    /**
     * 레이드 채팅 메시지를 전송한다.
     *
     * @param raidId       메시지를 전송할 레이드 ID
     * @param rawPrincipal SecurityContext에서 주입된 principal. GuestPrincipal이면 403을 반환한다
     * @param request      메시지 전송 요청 DTO
     * @return 저장된 채팅 메시지 응답 (HTTP 201)
     * @throws BusinessException 게스트 principal인 경우 ({@link ChatErrorCode#CHAT_GUEST_NOT_ALLOWED}, HTTP 403)
     * @since 2026-04-23
     */
    @PostMapping
    public ResponseEntity<ChatMessageResponse> sendMessage(
            @PathVariable final UUID raidId,
            @AuthenticationPrincipal final Object rawPrincipal,
            @Valid @RequestBody final SendMessageRequest request
    ) {
        if (!(rawPrincipal instanceof UserPrincipal principal)) {
            throw new BusinessException(ChatErrorCode.CHAT_GUEST_NOT_ALLOWED);
        }
        final UUID senderId = principal.userId();
        final ChatMessageResponse response = this.chatMessageService.send(raidId, senderId, request.content());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
