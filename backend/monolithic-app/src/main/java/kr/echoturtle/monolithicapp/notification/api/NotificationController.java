package kr.echoturtle.monolithicapp.notification.api;

import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.notification.api.dto.NotificationActionResponse;
import kr.echoturtle.monolithicapp.notification.api.dto.NotificationListResponse;
import kr.echoturtle.monolithicapp.notification.api.dto.UnreadCountResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 알림(notification) 도메인 stub 컨트롤러 — 정식 도메인 구현 전 프런트 200 응답을 보장하기 위한 임시 엔드포인트.
 *
 * <p>정식 도메인(Entity/Repository/Service/이벤트 트리거)은 후속 이슈에서 구현 예정이다.</p>
 *
 * <p>모든 엔드포인트는 인증을 요구한다 (SecurityConfig {@code anyRequest().authenticated()}).</p>
 *
 * <p>응답 스키마는 프런트 기대 스펙
 * ({@code frontend/src/types/index.ts} {@code Notification} / {@code PagedResponse<T>})에 정확히 맞춘다.</p>
 *
 * <p>planning alias 매핑을 통해 두 경로를 동시에 지원한다:</p>
 * <ul>
 *   <li>{@code GET  /api/v1/notifications/unread-count} + {@code GET  /notifications/unread-count}</li>
 *   <li>{@code GET  /api/v1/notifications} + {@code GET  /notifications}</li>
 *   <li>{@code PATCH /api/v1/notifications/{notificationId}/read} + {@code PATCH /notifications/{notificationId}/read}</li>
 *   <li>{@code POST /api/v1/notifications/read-all} + {@code POST /notifications/read-all}</li>
 * </ul>
 *
 * @since 2026-04-27
 */
@RestController
@RequiredArgsConstructor
public class NotificationController {

    /**
     * 읽지 않은 알림 수를 조회한다 (stub 응답이며 실제 데이터 처리는 후속 이슈).
     *
     * @param principal JWT로부터 주입된 사용자 principal
     * @return 200 OK + 읽지 않은 알림 수 (항상 0)
     * @since 2026-04-27
     */
    @GetMapping({"/api/v1/notifications/unread-count", "/notifications/unread-count"})
    public ResponseEntity<UnreadCountResponse> getUnreadCount(
            @AuthenticationPrincipal final UserPrincipal principal) {
        return ResponseEntity.ok(new UnreadCountResponse(0));
    }

    /**
     * 알림 목록을 페이징 조회한다 (stub 응답이며 실제 데이터 처리는 후속 이슈).
     *
     * @param principal JWT로부터 주입된 사용자 principal
     * @param page      페이지 번호 (1-based, 기본값 1)
     * @param size      페이지 크기 (기본값 20)
     * @return 200 OK + 빈 알림 목록 응답
     * @since 2026-04-27
     */
    @GetMapping({"/api/v1/notifications", "/notifications"})
    public ResponseEntity<NotificationListResponse> listNotifications(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam(defaultValue = "1") final int page,
            @RequestParam(defaultValue = "20") final int size) {
        return ResponseEntity.ok(NotificationListResponse.empty(page, size));
    }

    /**
     * 특정 알림을 읽음 처리한다 (stub 응답이며 실제 데이터 처리는 후속 이슈).
     *
     * @param principal      JWT로부터 주입된 사용자 principal
     * @param notificationId 읽음 처리할 알림 식별자
     * @return 200 OK + 성공 응답 (항상 success: true)
     * @since 2026-04-27
     */
    @PatchMapping({"/api/v1/notifications/{notificationId}/read", "/notifications/{notificationId}/read"})
    public ResponseEntity<NotificationActionResponse> markAsRead(
            @AuthenticationPrincipal final UserPrincipal principal,
            @PathVariable final String notificationId) {
        return ResponseEntity.ok(NotificationActionResponse.ok());
    }

    /**
     * 모든 알림을 읽음 처리한다 (stub 응답이며 실제 데이터 처리는 후속 이슈).
     *
     * @param principal JWT로부터 주입된 사용자 principal
     * @return 200 OK + 성공 응답 (항상 success: true)
     * @since 2026-04-27
     */
    @PostMapping({"/api/v1/notifications/read-all", "/notifications/read-all"})
    public ResponseEntity<NotificationActionResponse> markAllAsRead(
            @AuthenticationPrincipal final UserPrincipal principal) {
        return ResponseEntity.ok(NotificationActionResponse.ok());
    }
}
