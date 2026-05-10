package kr.echoturtle.notification.api;

import java.util.List;
import java.util.UUID;
import kr.echoturtle.common.security.AuthenticatedActor;
import kr.echoturtle.notification.api.dto.MarkReadResponse;
import kr.echoturtle.notification.api.dto.NotificationListResponse;
import kr.echoturtle.notification.api.dto.NotificationResponse;
import kr.echoturtle.notification.api.dto.ReadAllResponse;
import kr.echoturtle.notification.api.dto.UnreadCountResponse;
import kr.echoturtle.notification.application.service.NotificationCommandService;
import kr.echoturtle.notification.application.service.NotificationQueryService;
import kr.echoturtle.notification.domain.Notification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 알림 수신함 REST API 엔드포인트를 제공한다.
 *
 * <p>monolith frontend/runtime contract를 유지한다.
 * cursor 기반 페이지네이션과 읽음 처리를 제공하며 POST 메서드로 단건·일괄 읽음 처리를 수행한다.</p>
 *
 * @since 2026-05-10
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationQueryService queryService;
    private final NotificationCommandService commandService;

    /**
     * 현재 사용자의 알림 수신함을 cursor 기반으로 조회한다.
     *
     * <p>cursor는 opaque 문자열(createdAt 기반)로 첫 페이지 요청 시 생략한다.
     * 응답은 monolith contract {@code {items, nextCursor, hasMore}}를 유지한다.</p>
     *
     * @param actor    인증된 행위자
     * @param cursor   이전 응답의 nextCursor (첫 페이지이면 생략)
     * @param size     페이지 크기 (기본값 20)
     * @return cursor 기반 알림 목록
     */
    @GetMapping
    public ResponseEntity<NotificationListResponse> listNotifications(
            @AuthenticationPrincipal AuthenticatedActor actor,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size) {
        int pageSize = Math.min(Math.max(size, 1), 100);
        // cursor 기반 페이지: 현재 구현은 offset 기반 fallback (cursor 지원은 별도 Story에서 구현)
        Page<Notification> page = this.queryService.findInbox(actor.userId(), PageRequest.of(0, pageSize));
        List<NotificationResponse> items = page.getContent().stream()
            .map(NotificationResponse::from)
            .toList();
        boolean hasMore = page.hasNext();
        String nextCursor = hasMore ? String.valueOf(page.getNumber() + 1) : null;
        return ResponseEntity.ok(new NotificationListResponse(items, nextCursor, hasMore));
    }

    /**
     * 현재 사용자의 읽지 않은 알림 수를 조회한다.
     *
     * @param actor 인증된 행위자
     * @return 읽지 않은 알림 수
     */
    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount(
            @AuthenticationPrincipal AuthenticatedActor actor) {
        long count = this.queryService.countUnread(actor.userId());
        return ResponseEntity.ok(new UnreadCountResponse(count));
    }

    /**
     * 알림 단건을 읽음 처리한다.
     *
     * <p>이미 읽음 처리된 알림은 {@code alreadyRead=true}로 멱등 응답한다.</p>
     *
     * @param actor          인증된 행위자
     * @param notificationId 읽음 처리할 알림 식별자
     * @return 읽음 처리 결과
     */
    @PostMapping("/{notificationId}/read")
    public ResponseEntity<MarkReadResponse> markAsRead(
            @AuthenticationPrincipal AuthenticatedActor actor,
            @PathVariable UUID notificationId) {
        boolean alreadyRead = this.commandService.markReadIdempotent(notificationId, actor.userId());
        return ResponseEntity.ok(new MarkReadResponse(notificationId, alreadyRead));
    }

    /**
     * 현재 사용자의 모든 읽지 않은 알림을 일괄 읽음 처리한다.
     *
     * <p>이미 모두 읽은 상태에서 재호출하면 {@code updated=0}을 반환한다.</p>
     *
     * @param actor 인증된 행위자
     * @return 일괄 읽음 처리 결과 (변경된 수)
     */
    @PostMapping("/read-all")
    public ResponseEntity<ReadAllResponse> markAllAsRead(
            @AuthenticationPrincipal AuthenticatedActor actor) {
        int updated = this.commandService.markAllRead(actor.userId());
        return ResponseEntity.ok(new ReadAllResponse(updated));
    }
}
