package kr.echoturtle.monolithicapp.notification.api;

import com.fasterxml.jackson.databind.JsonNode;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.notification.api.dto.NotificationPreferencePatchRequest;
import kr.echoturtle.monolithicapp.notification.api.dto.NotificationPreferenceResponse;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationPreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 사용자 알림 토글 설정 컨트롤러 (canonical).
 *
 * <p>인증된 사용자의 알림 수신 여부 조회 및 부분 갱신을 제공한다.</p>
 *
 * @since 2026-04-28
 */
@RestController
@RequestMapping("/api/v1/users/me/notification-preferences")
@RequiredArgsConstructor
public class UserNotificationPreferenceController {

    private final NotificationPreferenceService notificationPreferenceService;

    /**
     * 사용자의 알림 토글 설정을 조회한다.
     *
     * <p>row가 없으면 기본값으로 lazy insert한 후 반환한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @return 알림 토글 설정
     * @since 2026-04-28
     */
    @GetMapping
    public ResponseEntity<NotificationPreferenceResponse> getPreferences(
            @AuthenticationPrincipal final UserPrincipal principal) {
        return ResponseEntity.ok(
                NotificationPreferenceResponse.from(
                        this.notificationPreferenceService.get(principal.userId())));
    }

    /**
     * 사용자의 알림 토글 설정을 부분 갱신한다.
     *
     * <p>지정한 필드만 변경하고 나머지는 기존 값을 유지한다.
     * 허용 필드({@code raidStartEnabled}, {@code pointsEarnedEnabled}, {@code raidEndEnabled}, {@code webPushEnabled})
     * 외의 키 또는 non-boolean 값은 400으로 거부한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param body      부분 갱신할 필드 맵
     * @return 갱신된 알림 토글 설정
     * @since 2026-04-28
     */
    @PatchMapping
    public ResponseEntity<NotificationPreferenceResponse> patchPreferences(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestBody final Map<String, JsonNode> body) {
        final NotificationPreferencePatchRequest request = NotificationPreferencePatchRequest.from(body);
        return ResponseEntity.ok(
                NotificationPreferenceResponse.from(
                        this.notificationPreferenceService.patch(principal.userId(), request.toCommand())));
    }
}
