package kr.echoturtle.notification.api;

import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.notification.application.NotificationPreferencePatchCommand;
import kr.echoturtle.notification.application.NotificationPreferenceService;
import kr.echoturtle.notification.application.NotificationPreferenceView;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사용자 알림 수신 환경설정 Canonical API 컨트롤러.
 *
 * <p>인증된 사용자가 자신의 알림 수신 환경설정을 조회하거나 수정한다.
 * Deprecated alias 컨트롤러인 {@link UserNotificationPreferenceAliasController} 에서 위임받는다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/users/me/notification-preferences")
@PreAuthorize("hasRole('USER')")
@RequiredArgsConstructor
public class UserNotificationPreferenceController {

    private final NotificationPreferenceService notificationPreferenceService;

    /**
     * 현재 사용자의 알림 수신 환경설정을 조회한다.
     *
     * <p>환경설정 row 가 없으면 기본값으로 생성한 후 반환한다 (idempotent get-or-create).</p>
     *
     * @param principal 인증된 사용자 principal
     * @return 200 OK + 현재 환경설정
     * @since 2026-05-17
     */
    @GetMapping
    public ResponseEntity<NotificationPreferenceResponse> get(
            @AuthenticationPrincipal final UserPrincipal principal
    ) {
        final NotificationPreferenceView view = this.notificationPreferenceService.getOrCreate(principal.userId());
        return ResponseEntity.ok(NotificationPreferenceResponse.from(view));
    }

    /**
     * 현재 사용자의 알림 수신 환경설정을 수정한다.
     *
     * <p>변경할 필드만 요청 본문에 포함하면 된다.
     * 지원하지 않는 키, null 값, non-boolean 값은 400 으로 거부된다.</p>
     *
     * @param request   환경설정 변경 요청 DTO
     * @param principal 인증된 사용자 principal
     * @return 200 OK + 변경 후 환경설정
     * @since 2026-05-17
     */
    @PatchMapping
    public ResponseEntity<NotificationPreferenceResponse> patch(
            @RequestBody final NotificationPreferencePatchRequest request,
            @AuthenticationPrincipal final UserPrincipal principal
    ) {
        final NotificationPreferencePatchCommand command =
                this.notificationPreferenceService.buildCommand(
                        request.fields() != null ? request.fields() : java.util.Collections.emptyMap()
                );

        final NotificationPreferenceView view =
                this.notificationPreferenceService.patch(principal.userId(), command);

        return ResponseEntity.ok(NotificationPreferenceResponse.from(view));
    }
}
