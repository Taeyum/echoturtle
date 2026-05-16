package kr.echoturtle.monolithicapp.user.api;

import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.NicknameAvailabilityResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사용자 프로필 관리 컨트롤러 — {@code /api/v1/users/me} 공개 엔드포인트.
 *
 * <p>모든 엔드포인트는 JWT 인증을 요구한다. {@code @AuthenticationPrincipal}이 null이면
 * Spring Security가 401을 반환한다.</p>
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

    @GetMapping({"/api/v1/users/nickname/check", "/users/nickname/check"})
    public ResponseEntity<NicknameAvailabilityResponse> checkNickname(
            @AuthenticationPrincipal final UserPrincipal principal,
            @RequestParam final String nickname) {
        return ResponseEntity.ok(this.userService.checkNickname(principal.userId(), nickname));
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
