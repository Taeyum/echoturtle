package kr.echoturtle.monolithicapp.notification.api;

import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.notification.api.dto.MarkReadResponse;
import kr.echoturtle.monolithicapp.notification.api.dto.NotificationListResponse;
import kr.echoturtle.monolithicapp.notification.api.dto.ReadAllResponse;
import kr.echoturtle.monolithicapp.notification.api.dto.UnreadCountResponse;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationQueryParameterException;
import kr.echoturtle.monolithicapp.notification.application.port.RateLimiterPort;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationFilter;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.util.UUID;

/**
 * 알림 inbox 컨트롤러.
 *
 * <p>인증된 사용자의 알림 목록 조회, 읽지 않은 알림 수 조회, 단건·일괄 읽음 처리를 제공한다.</p>
 *
 * @since 2026-04-28
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationQueryService notificationQueryService;
    private final RateLimiterPort rateLimiterPort;
    private final Clock systemClock;

    /**
     * 사용자별 알림 inbox를 cursor 기반으로 조회한다.
     *
     * @param principal  인증된 사용자 principal
     * @param cursor     이전 응답의 nextCursor (첫 페이지이면 생략)
     * @param size       페이지 크기 (1~100, 기본값 20)
     * @param filterParam 조회 필터 문자열 (ALL/UNREAD, 기본값 ALL)
     * @return 알림 cursor 목록
     * @throws InvalidNotificationQueryParameterException size 범위 초과 또는 허용되지 않는 filter 값인 경우
     * @since 2026-04-28
     */
    @GetMapping
    public ResponseEntity<NotificationListResponse> listNotifications(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(required = false) final String cursor,
            @RequestParam(defaultValue = "20") final int size,
            @RequestParam(name = "filter", required = false) final String filterParam) {

        final NotificationFilter filter = resolveFilter(filterParam);
        final NotificationListResponse response = NotificationListResponse.from(
                this.notificationQueryService.list(principal.userId(), filter, cursor, size));
        return ResponseEntity.ok(response);
    }

    /**
     * 사용자의 읽지 않은 알림 수를 반환한다.
     *
     * @param principal 인증된 사용자 principal
     * @return 읽지 않은 알림 수
     * @since 2026-04-28
     */
    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount(
            @AuthenticationPrincipal final UserPrincipal principal) {
        return ResponseEntity.ok(
                UnreadCountResponse.from(this.notificationQueryService.unreadCount(principal.userId())));
    }

    /**
     * 단건 알림을 읽음 처리한다.
     *
     * <p>이미 읽음 처리된 알림은 {@code alreadyRead=true}로 멱등 응답한다.</p>
     *
     * @param principal      인증된 사용자 principal
     * @param notificationId 읽음 처리할 알림 식별자
     * @return 읽음 처리 결과
     * @since 2026-04-28
     */
    @PostMapping("/{notificationId}/read")
    public ResponseEntity<MarkReadResponse> markAsRead(
            @AuthenticationPrincipal final UserPrincipal principal,
            @PathVariable final UUID notificationId) {
        return ResponseEntity.ok(
                MarkReadResponse.from(
                        this.notificationQueryService.markRead(principal.userId(), notificationId, this.systemClock)));
    }

    /**
     * 사용자의 모든 읽지 않은 알림을 일괄 읽음 처리한다.
     *
     * <p>이미 모두 읽은 상태에서 재호출하면 {@code updated=0}을 반환한다.
     * 사용자별 60초 윈도우 안에 5회를 초과하면 429를 반환한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @return 일괄 읽음 처리 결과
     * @throws kr.echoturtle.monolithicapp.notification.application.exception.RateLimitedException 빈도 제한 초과 시
     * @since 2026-04-28
     */
    @PostMapping("/read-all")
    public ResponseEntity<ReadAllResponse> markAllAsRead(
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.rateLimiterPort.check(principal.userId(), "read-all", 5, 60);
        return ResponseEntity.ok(
                ReadAllResponse.from(
                        this.notificationQueryService.markAllRead(principal.userId(), this.systemClock)));
    }

    private NotificationFilter resolveFilter(final String filterParam) {
        if (filterParam == null || filterParam.isBlank()) {
            return NotificationFilter.ALL;
        }
        try {
            return NotificationFilter.valueOf(filterParam.toUpperCase());
        } catch (final IllegalArgumentException e) {
            throw new InvalidNotificationQueryParameterException(
                    "허용되지 않는 filter 값입니다: " + filterParam + " (허용값: ALL, UNREAD)");
        }
    }
}
