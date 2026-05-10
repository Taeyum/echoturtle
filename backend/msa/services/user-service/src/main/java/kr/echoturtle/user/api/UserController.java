package kr.echoturtle.user.api;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.common.security.AuthenticatedActor;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.user.api.dto.NicknameUpdateRequest;
import kr.echoturtle.user.api.dto.OAuthLinkResponse;
import kr.echoturtle.user.api.dto.UserResponse;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserOAuthLink;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 사용자 관련 REST API 엔드포인트를 제공한다.
 *
 * <p>Gateway를 통해 인증된 사용자만 접근할 수 있다.
 * SecurityContext의 {@link AuthenticatedActor}에서 사용자 ID를 추출한다.</p>
 *
 * @since 2026-05-10
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserQueryService userQueryService;
    private final UserCommandService userCommandService;

    /**
     * 현재 로그인 사용자의 정보를 조회한다.
     *
     * @param actor 인증된 행위자 (SecurityContext Principal)
     * @return 사용자 정보 응답
     */
    @GetMapping("/me")
    public ResponseEntity<UserResponse> getMe(@AuthenticationPrincipal AuthenticatedActor actor) {
        UUID userId = actor.userId();
        User user = this.userQueryService.findById(userId);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    /**
     * 현재 로그인 사용자의 닉네임을 변경한다.
     *
     * @param actor   인증된 행위자
     * @param request 닉네임 변경 요청
     * @return 변경된 사용자 정보 응답
     */
    @PatchMapping("/me/nickname")
    public ResponseEntity<UserResponse> updateNickname(
            @AuthenticationPrincipal AuthenticatedActor actor,
            @Valid @RequestBody NicknameUpdateRequest request) {
        UUID userId = actor.userId();
        User user = this.userCommandService.changeNickname(userId, request.nickname());
        return ResponseEntity.ok(UserResponse.from(user));
    }

    /**
     * 현재 로그인 사용자의 OAuth 연결 목록을 조회한다.
     *
     * @param actor 인증된 행위자
     * @return OAuth 연결 목록
     */
    @GetMapping("/me/oauth-links")
    public ResponseEntity<List<OAuthLinkResponse>> getOAuthLinks(
            @AuthenticationPrincipal AuthenticatedActor actor) {
        UUID userId = actor.userId();
        List<UserOAuthLink> links = this.userQueryService.findOAuthLinks(userId);
        List<OAuthLinkResponse> response = links.stream()
            .map(OAuthLinkResponse::from)
            .toList();
        return ResponseEntity.ok(response);
    }

    /**
     * 전체 사용자 목록을 페이지로 조회한다 (관리자 전용).
     *
     * @param pageable 페이징 정보 (기본 20건)
     * @return 사용자 페이지
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<UserResponse>> listAll(
            @PageableDefault(size = 20) Pageable pageable) {
        Page<UserResponse> result = this.userQueryService.findAll(pageable)
            .map(UserResponse::from);
        return ResponseEntity.ok(result);
    }
}
