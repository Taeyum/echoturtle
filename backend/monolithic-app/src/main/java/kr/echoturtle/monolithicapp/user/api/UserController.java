package kr.echoturtle.monolithicapp.user.api;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.NotificationSettingsUpdateRequest;
import kr.echoturtle.monolithicapp.user.dto.NotificationSettingsUpdateResponse;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateRequest;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateResponse;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사용자 프로필 관리 컨트롤러 — {@code /api/v1/users/me} 공개 엔드포인트 4종.
 *
 * <p>planning alias 매핑을 통해 두 경로를 동시에 지원한다:</p>
 * <ul>
 *   <li>{@code GET    /api/v1/users/me} (spec) + {@code GET    /users/me} (alias)</li>
 *   <li>{@code PATCH  /api/v1/users/me} (spec) + {@code PATCH  /users/me} (alias)</li>
 *   <li>{@code DELETE /api/v1/users/me} (spec) + {@code DELETE /users/me} (alias)</li>
 *   <li>{@code PATCH  /api/v1/users/me/notifications} (spec) + {@code PATCH  /users/me/notifications} (alias) — 알림 설정 stub</li>
 * </ul>
 *
 * <p>모든 엔드포인트는 JWT 인증을 요구한다. {@code @AuthenticationPrincipal}이 null이면
 * Spring Security가 401을 반환한다.</p>
 *
 * <p>설계 근거: API spec 200_user-service-design-v3 §B, 01_architecture.md §6.1</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * 현재 로그인한 사용자의 프로필을 조회한다.
     *
     * <p>JWT 인증이 없으면 Spring Security가 401 Unauthorized를 반환한다.</p>
     *
     * @param principal JWT로부터 주입된 사용자 principal
     * @return 200 OK + 사용자 응답
     * @since 2026-04-23
     */
    @GetMapping({"/api/v1/users/me", "/users/me"})
    public ResponseEntity<UserResponse> getMe(
            @AuthenticationPrincipal final UserPrincipal principal) {
        return ResponseEntity.ok(this.userService.getMe(principal.userId()));
    }

    /**
     * 현재 로그인한 사용자의 프로필(표시 이름)을 수정한다.
     *
     * @param principal JWT로부터 주입된 사용자 principal
     * @param req       수정 요청 본문 (@Size(max=50) nickname)
     * @return 200 OK + 수정된 프로필 응답
     * @since 2026-04-23
     */
    @PatchMapping({"/api/v1/users/me", "/users/me"})
    public ResponseEntity<ProfileUpdateResponse> updateMe(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final ProfileUpdateRequest req) {
        return ResponseEntity.ok(this.userService.updateMyProfile(principal.userId(), req));
    }

    /**
     * 현재 로그인한 사용자의 알림 수신 설정을 갱신한다 (stub).
     *
     * <p>정식 알림 도메인 구현 전 프런트 200 응답 보장을 위한 임시 엔드포인트이며,
     * 본 단계에서는 요청 본문을 검증만 하고 즉시 success 응답을 반환한다.
     * 영속 처리는 후속 이슈에서 구현한다.</p>
     *
     * @param principal JWT로부터 주입된 사용자 principal (Security 인증 강제용)
     * @param req       알림 수신 설정 갱신 요청 본문
     * @return 200 OK + 성공 응답 (항상 success: true)
     * @since 2026-04-27
     */
    @PatchMapping({"/api/v1/users/me/notifications", "/users/me/notifications"})
    public ResponseEntity<NotificationSettingsUpdateResponse> updateMyNotificationSettings(
            @AuthenticationPrincipal final UserPrincipal principal,
            @Valid @RequestBody final NotificationSettingsUpdateRequest req) {
        return ResponseEntity.ok(new NotificationSettingsUpdateResponse(true));
    }

    /**
     * 현재 로그인한 사용자를 탈퇴(소프트 삭제)한다.
     *
     * <p>PII를 익명화하고 {@code anonymizedAt}을 설정한다.
     * 실제 row는 삭제하지 않는다.</p>
     *
     * @param principal JWT로부터 주입된 사용자 principal
     * @return 204 No Content
     * @since 2026-04-23
     */
    @DeleteMapping({"/api/v1/users/me", "/users/me"})
    public ResponseEntity<Void> deleteMe(
            @AuthenticationPrincipal final UserPrincipal principal) {
        this.userService.deactivateMe(principal.userId());
        return ResponseEntity.noContent().build();
    }
}
