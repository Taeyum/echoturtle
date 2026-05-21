package kr.echoturtle.monolithicapp.notification.api;

import com.fasterxml.jackson.databind.JsonNode;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.notification.api.dto.NotificationPreferencePatchRequest;
import kr.echoturtle.monolithicapp.notification.api.dto.NotificationPreferenceResponse;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationPreferenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 알림 토글 설정 deprecated alias 컨트롤러 (transitional).
 *
 * <p>{@code PATCH /api/v1/users/me/notifications} 경로를 한시적으로 노출한다.
 * 모든 요청은 canonical {@code /api/v1/users/me/notification-preferences}로 위임하며,
 * 응답에 {@code Deprecation}, {@code Sunset}, {@code Link} 헤더를 자동으로 부착한다.</p>
 *
 * <p>Sunset 일자: 2026-05-11. 해당 날짜 이후 본 컨트롤러를 제거하고
 * canonical 컨트롤러만 유지한다.</p>
 *
 * @since 2026-04-28
 * @deprecated 2026-05-11에 제거 예정. {@code PATCH /api/v1/users/me/notification-preferences}를 사용한다.
 */
@Deprecated(forRemoval = true)
@RestController
@RequestMapping("/api/v1/users/me/notifications")
@RequiredArgsConstructor
public class UserNotificationPreferenceAliasController {

    static final String HEADER_DEPRECATION = "Deprecation";
    static final String HEADER_SUNSET = "Sunset";
    static final String HEADER_LINK = "Link";

    static final String DEPRECATION_VALUE = "true";
    static final String SUNSET_VALUE = "Sun, 11 May 2026 00:00:00 GMT";
    static final String LINK_VALUE = "</api/v1/users/me/notification-preferences>; rel=\"successor-version\"";

    private final NotificationPreferenceService notificationPreferenceService;

    /**
     * 알림 토글 설정을 부분 갱신한다 (deprecated alias).
     *
     * <p>canonical {@code PATCH /api/v1/users/me/notification-preferences}와 동일하게 처리하며
     * 응답 헤더에 sunset 정보를 부착한다.</p>
     *
     * @param principal 인증된 사용자 principal
     * @param body      부분 갱신할 필드 맵
     * @return 갱신된 알림 토글 설정 (Deprecation/Sunset/Link 헤더 포함)
     * @since 2026-04-28
     * @deprecated 2026-05-11에 제거 예정. {@code PATCH /api/v1/users/me/notification-preferences}를 사용한다.
     */
    @Deprecated(forRemoval = true)
    @PatchMapping
    public ResponseEntity<NotificationPreferenceResponse> patchPreferencesAlias(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestBody final Map<String, JsonNode> body) {

        final NotificationPreferencePatchRequest request = NotificationPreferencePatchRequest.from(body);
        final NotificationPreferenceResponse response = NotificationPreferenceResponse.from(
                this.notificationPreferenceService.patch(principal.userId(), request.toCommand()));

        final HttpHeaders headers = new HttpHeaders();
        headers.add(HEADER_DEPRECATION, DEPRECATION_VALUE);
        headers.add(HEADER_SUNSET, SUNSET_VALUE);
        headers.add(HEADER_LINK, LINK_VALUE);

        return ResponseEntity.ok().headers(headers).body(response);
    }
}
