package kr.echoturtle.notification.api;

import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.notification.application.NotificationPreferencePatchCommand;
import kr.echoturtle.notification.application.NotificationPreferenceService;
import kr.echoturtle.notification.application.NotificationPreferenceView;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사용자 알림 수신 환경설정 Deprecated Alias 컨트롤러.
 *
 * <p>{@code PATCH /api/v1/users/me/notifications} 는 deprecated 엔드포인트로,
 * Canonical 엔드포인트인 {@code /api/v1/users/me/notification-preferences} 로 이전할 것을 권장한다.</p>
 *
 * <p>Sunset 일자: {@code 2026-08-15}. 이후에는 제거될 예정이다.</p>
 *
 * @since 2026-05-17
 */
@RestController
@RequestMapping("/api/v1/users/me/notifications")
@PreAuthorize("hasRole('USER')")
@RequiredArgsConstructor
public class UserNotificationPreferenceAliasController {

    public static final String SUNSET_DATE = "Fri, 15 Aug 2026 00:00:00 GMT";
    public static final String SUCCESSOR_LINK =
            "</api/v1/users/me/notification-preferences>; rel=\"successor-version\"";

    private final NotificationPreferenceService notificationPreferenceService;

    /**
     * 알림 수신 환경설정을 수정한다 (deprecated).
     *
     * <p>Canonical 엔드포인트({@code PATCH /api/v1/users/me/notification-preferences}) 로 위임하며,
     * 응답 헤더에 {@code Deprecation: true}, {@code Sunset}, {@code Link} 를 부착한다.</p>
     *
     * @param request   환경설정 변경 요청 DTO
     * @param principal 인증된 사용자 principal
     * @return 200 OK + 변경 후 환경설정 (Deprecation/Sunset/Link 헤더 포함)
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

        return ResponseEntity.ok()
                .header("Deprecation", "true")
                .header("Sunset", SUNSET_DATE)
                .header(HttpHeaders.LINK, SUCCESSOR_LINK)
                .body(NotificationPreferenceResponse.from(view));
    }
}
