package kr.echoturtle.monolithicapp.engagement.api.sse;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.port.in.IssueSseTicketUseCase;
import kr.echoturtle.monolithicapp.engagement.dto.SseTicketIssueRequest;
import kr.echoturtle.monolithicapp.engagement.dto.SseTicketResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SSE ticket 발급 REST 컨트롤러.
 *
 * <p>EventSource는 Authorization 헤더 전달이 불가하므로, SSE 연결 전에
 * 단기 1회용 ticket(TTL 10s)을 발급하여 query string 인증을 위임한다.
 * Guest principal은 {@code @PreAuthorize} SpEL에서 차단된다.</p>
 *
 * @since 2026-05
 */
@RestController
@RequestMapping("/api/v1/sse/tickets")
@RequiredArgsConstructor
public class SseTicketController {

    private final IssueSseTicketUseCase ticketService;

    /**
     * 인증된 사용자에게 SSE 구독용 ticket을 발급한다.
     *
     * @param principal 인증된 사용자 principal
     * @param request   ticket 발급 요청 (raidId 필수)
     * @return 201 Created + 발급된 ticket, raidId, 만료 시각, TTL 초
     */
    @PostMapping
    @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(authentication)")
    public ResponseEntity<SseTicketResponse> issue(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final SseTicketIssueRequest request
    ) {
        final SseTicketResponse response = this.ticketService.issue(principal.userId(), request.raidId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
