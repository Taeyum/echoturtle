package kr.echoturtle.notification.api;

import kr.echoturtle.common.security.AuthenticatedActor;
import kr.echoturtle.notification.api.dto.NotificationPreferenceResponse;
import kr.echoturtle.notification.api.dto.PreferenceUpdateRequest;
import kr.echoturtle.notification.application.service.NotificationCommandService;
import kr.echoturtle.notification.application.service.NotificationQueryService;
import kr.echoturtle.notification.domain.NotificationPreference;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사용자 알림 수신 설정 REST API 엔드포인트를 제공한다.
 *
 * <p>monolith canonical endpoint {@code /api/v1/users/me/notification-preferences}를 유지한다.
 * GET으로 설정 조회, PATCH로 부분 갱신을 수행한다.</p>
 *
 * @since 2026-05-10
 */
@RestController
@RequestMapping("/api/v1/users/me/notification-preferences")
@RequiredArgsConstructor
public class UserNotificationPreferenceController {

    private final NotificationQueryService queryService;
    private final NotificationCommandService commandService;

    /**
     * 현재 사용자의 알림 수신 설정을 조회한다.
     *
     * <p>설정이 없으면 기본값(모두 활성)으로 반환한다.</p>
     *
     * @param actor 인증된 행위자
     * @return 알림 수신 설정
     */
    @GetMapping
    public ResponseEntity<NotificationPreferenceResponse> getPreferences(
            @AuthenticationPrincipal AuthenticatedActor actor) {
        NotificationPreference pref = this.queryService.findPreference(actor.userId());
        return ResponseEntity.ok(NotificationPreferenceResponse.from(pref));
    }

    /**
     * 현재 사용자의 알림 수신 설정을 변경한다.
     *
     * @param actor   인증된 행위자
     * @param request 알림 수신 설정 변경 요청
     * @return 변경된 알림 수신 설정
     */
    @PatchMapping
    public ResponseEntity<NotificationPreferenceResponse> updatePreferences(
            @AuthenticationPrincipal AuthenticatedActor actor,
            @RequestBody PreferenceUpdateRequest request) {
        NotificationPreference updated = this.commandService.updatePreference(
            actor.userId(),
            request.raidEventsEnabled(),
            request.chatEventsEnabled(),
            request.systemEnabled()
        );
        return ResponseEntity.ok(NotificationPreferenceResponse.from(updated));
    }
}
