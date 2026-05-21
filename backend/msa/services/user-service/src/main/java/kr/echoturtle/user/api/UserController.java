package kr.echoturtle.user.api;

import jakarta.validation.Valid;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.common.security.AuthenticatedActor;
import kr.echoturtle.user.api.dto.NicknameAvailabilityResponse;
import kr.echoturtle.user.api.dto.NicknameUpdateRequest;
import kr.echoturtle.user.api.dto.OAuthLinkResponse;
import kr.echoturtle.user.api.dto.ProfileUpdateRequest;
import kr.echoturtle.user.api.dto.ProfileUpdateResponse;
import kr.echoturtle.user.api.dto.UserResponse;
import kr.echoturtle.user.application.NicknameAvailabilityService;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.application.UserProfileService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserOAuthLink;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    private static final DateTimeFormatter RFC_1123 =
            DateTimeFormatter.RFC_1123_DATE_TIME;

    private final UserQueryService userQueryService;
    private final UserCommandService userCommandService;
    private final NicknameAvailabilityService nicknameAvailabilityService;
    private final UserProfileService userProfileService;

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
     * 현재 로그인 사용자의 회원 탈퇴를 처리한다.
     *
     * <p>PII 를 즉시 익명화하고 {@code UserWithdrawn} Outbox event 를 발행한다.
     * 이미 탈퇴한 사용자에 대해서도 멱등하게 204 를 반환한다.
     * GUEST 상태에서는 403 을 반환한다.</p>
     *
     * @param actor 인증된 행위자 (SecurityContext Principal)
     * @return 204 No Content
     */
    @DeleteMapping("/me")
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<Void> deleteMe(@AuthenticationPrincipal AuthenticatedActor actor) {
        UUID userId = actor.userId();
        this.userCommandService.withdraw(userId);
        return ResponseEntity.noContent().build();
    }

    /**
     * 현재 로그인 사용자의 프로필(닉네임, 프로필 이미지)을 수정한다.
     *
     * <p>닉네임과 profileImageUrl 모두 nullable partial update를 지원한다.
     * null 필드는 기존 값을 유지한다.
     * 닉네임이 non-null이면 형식 검증(400) 및 중복 검사(409)를 수행한다.</p>
     *
     * @param actor   인증된 행위자
     * @param request 프로필 수정 요청
     * @return 수정된 프로필 응답
     */
    @PatchMapping("/me")
    public ResponseEntity<ProfileUpdateResponse> updateMyProfile(
            @AuthenticationPrincipal AuthenticatedActor actor,
            @Valid @RequestBody ProfileUpdateRequest request) {
        UUID userId = actor.userId();
        ProfileUpdateResponse response = this.userProfileService.updateMyProfile(userId, request);
        return ResponseEntity.ok(response);
    }

    /**
     * 현재 로그인 사용자의 닉네임을 변경한다.
     *
     * @param actor   인증된 행위자
     * @param request 닉네임 변경 요청
     * @return 변경된 사용자 정보 응답
     * @deprecated {@code PATCH /api/v1/users/me}로 통합되었다. 2026-06-17 이후 제거 예정.
     */
    @Deprecated(since = "2026-05-17", forRemoval = true)
    @PatchMapping("/me/nickname")
    public ResponseEntity<UserResponse> updateNickname(
            @AuthenticationPrincipal AuthenticatedActor actor,
            @Valid @RequestBody NicknameUpdateRequest request) {
        UUID userId = actor.userId();
        User user = this.userCommandService.changeNickname(userId, request.nickname());
        final String sunsetDate = RFC_1123.format(
                ZonedDateTime.of(2026, 6, 17, 0, 0, 0, 0, ZoneOffset.UTC));
        return ResponseEntity.ok()
            .header("Deprecation", "true")
            .header("Sunset", sunsetDate)
            .header(HttpHeaders.LINK, "</api/v1/users/me>; rel=\"successor-version\"")
            .body(UserResponse.from(user));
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
     * 지정한 닉네임이 현재 로그인 사용자에게 사용 가능한지 확인한다.
     *
     * <p>자기 자신이 현재 사용 중인 닉네임은 {@code available=true}를 반환한다.
     * 형식 위반(정규식 불일치)이거나 다른 사용자가 사용 중이면 {@code available=false}를 반환한다.</p>
     *
     * @param actor    인증된 행위자
     * @param nickname 검사할 닉네임 (query parameter)
     * @return 닉네임 사용 가능 여부 응답
     */
    @GetMapping("/nickname/check")
    public ResponseEntity<NicknameAvailabilityResponse> checkNicknameAvailability(
            @AuthenticationPrincipal AuthenticatedActor actor,
            @RequestParam String nickname) {
        UUID userId = actor.userId();
        boolean available = this.nicknameAvailabilityService.isAvailable(userId, nickname);
        NicknameAvailabilityResponse response = available
                ? NicknameAvailabilityResponse.ofAvailable()
                : NicknameAvailabilityResponse.ofUnavailable();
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
