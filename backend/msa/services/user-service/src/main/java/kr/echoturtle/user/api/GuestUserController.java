package kr.echoturtle.user.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.user.api.dto.UserResponse;
import kr.echoturtle.user.application.GuestContextResolverService;
import kr.echoturtle.user.application.GuestContextResolverService.GuestContext;
import kr.echoturtle.user.application.PromoteResult;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.domain.OAuthProvider;
import kr.echoturtle.user.domain.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;

/**
 * Gateway에서만 호출하는 내부 사용자 관리 API를 제공한다.
 *
 * <p>외부 클라이언트는 이 엔드포인트에 직접 접근할 수 없다.
 * Gateway의 NetworkPolicy 및 SecurityConfig의 /internal/** 인증 규칙으로 보호된다.</p>
 *
 * @since 2026-05-10
 */
@RestController
@RequestMapping("/internal/users")
@RequiredArgsConstructor
public class GuestUserController {

    private final UserCommandService userCommandService;
    private final GuestContextResolverService guestContextResolverService;

    /**
     * 게스트 사용자를 신규 생성한다.
     *
     * <p>Gateway가 최초 방문자를 식별한 후 호출한다.
     * 생성된 사용자의 ID가 게스트 세션 쿠키 값으로 사용된다.</p>
     *
     * @return 생성된 사용자 정보 (HTTP 201)
     */
    @PostMapping("/guest")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<UserResponse> createGuest() {
        User user = this.userCommandService.createGuest();
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(user));
    }

    /**
     * OAuth 연결 기준으로 기존 사용자를 반환하거나 신규 REGISTERED 사용자를 생성한다.
     *
     * <p>auth-service가 소셜 로그인 완료 후 호출한다.
     * guestId가 null이어도 신규 가입으로 처리되어 정상 응답한다.
     * 동일 (provider, externalId) 조합이 이미 존재하면 기존 사용자를 그대로 반환한다 (idempotent).
     * 응답 {@link PromoteResponse}는 auth-service의 PromoteResponse contract와 호환된다.</p>
     *
     * @param request 승격 요청 (Auth contract: guestId(null 허용), provider, externalId, nickname)
     * @return 기존 또는 신규 사용자의 userId, role, accountState
     */
    @PostMapping("/promote")
    public ResponseEntity<PromoteResponse> promote(@Valid @RequestBody PromoteRequest request) {
        PromoteResult result = this.userCommandService.promoteOrCreate(
            request.guestId(),
            OAuthProvider.valueOf(request.provider()),
            request.externalId(),
            request.email(),
            request.nickname()
        );
        return ResponseEntity.ok(PromoteResponse.from(result));
    }

    /**
     * guest_id(path variable)로 게스트 사용자를 조회한다.
     *
     * <p>Gateway의 {@code WebClientUserServiceClient}가 호출하는 canonical endpoint다.
     * 응답 {@link GuestUserResponse}는 Gateway {@code GuestUserDto}와 호환된다.
     * 사용자가 없으면 404를 반환하며 Gateway가 {@code /internal/users/guest}로 신규 생성을 요청한다.</p>
     *
     * @param guestId 게스트 세션 UUID (path variable)
     * @return 게스트 사용자 식별자 응답
     */
    @GetMapping("/guest/by-guest-id/{guestId}")
    public ResponseEntity<GuestUserResponse> findByGuestId(@PathVariable UUID guestId) {
        return this.guestContextResolverService.resolveByGuestId(guestId)
            .map(ctx -> ResponseEntity.ok(new GuestUserResponse(ctx.userId())))
            .orElse(ResponseEntity.notFound().build());
    }

    /**
     * guest_id(query param)로 사용자 컨텍스트를 조회한다.
     *
     * @param guestId 게스트 세션 UUID
     * @return 게스트 컨텍스트
     * @deprecated {@link #findByGuestId(UUID)} 사용. 이 endpoint는 제거 예정이다.
     */
    @Deprecated(since = "2026-05-10", forRemoval = true)
    @GetMapping("/guest-context")
    public ResponseEntity<GuestContext> getGuestContext(@RequestParam UUID guestId) {
        return this.guestContextResolverService.resolveByGuestId(guestId)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Gateway {@code GuestUserDto}와 호환되는 게스트 사용자 응답 DTO.
     *
     * @param id 게스트 사용자 UUID
     */
    public record GuestUserResponse(UUID id) {}

    /**
     * 사용자 승격 요청 DTO.
     *
     * <p>auth-service의 PromoteRequest와 동일한 field 구성을 유지한다.
     * guestId는 guest cookie 없는 신규 OAuth login 시 null이 허용된다.</p>
     *
     * @param guestId    승격 대상 게스트 사용자 ID (null 허용 — guest cookie 없는 신규 OAuth login)
     * @param provider   OAuth 제공자 (GOOGLE | KAKAO | NAVER)
     * @param externalId 제공자 sub claim (auth-service의 externalId와 동일)
     * @param email      이메일 주소 (null 허용 — 제공자가 email 미제공 시)
     * @param nickname   초기 닉네임 (null 허용)
     */
    public record PromoteRequest(
            UUID guestId,
            @NotBlank String provider,
            @NotBlank String externalId,
            String email,
            String nickname
    ) {}

    /**
     * 사용자 승격 응답 DTO.
     *
     * <p>auth-service의 PromoteResponse와 동일한 field 구성을 유지한다.
     * public API용 {@link kr.echoturtle.user.api.dto.UserResponse}와는 별개로,
     * internal promote 전용 contract를 표현한다.
     * {@code wasNewlyCreated}는 auth-service가 신규 가입 분기를 판단하기 위한 신뢰 출처(SoT)다.</p>
     *
     * <p>monolithic {@code AuthSessionResponse.user} parity 를 위해 nickname/email/profileImageUrl
     * 등 사용자 표시 필드를 함께 반환한다. auth-service 가 callback 응답 body 의 {@code user}
     * 필드를 구성할 때 본 응답을 그대로 매핑한다.</p>
     *
     * @param userId           승격된 사용자 ID
     * @param role             권한 (USER | ADMIN, GUEST 상태이면 null)
     * @param accountState     계정 상태 (GUEST | REGISTERED)
     * @param email            이메일 (REGISTERED 이면 non-null, GUEST/익명화 후 null)
     * @param nickname         닉네임 (nullable — 초기 OAuth 가입 시 provider 본명 또는 null)
     * @param profileImageUrl  프로필 이미지 URL 또는 data URL (nullable)
     * @param guestId          게스트 세션 ID (GUEST 이면 non-null, REGISTERED 이면 null)
     * @param promotedAt       GUEST → REGISTERED 전환 시각 (REGISTERED 이면 non-null)
     * @param anonymizedAt     익명화(탈퇴) 시각 (nullable)
     * @param lastActiveAt     마지막 활동 시각 (non-null)
     * @param createdAt        계정 생성 시각 (non-null)
     * @param wasNewlyCreated  {@code true}이면 이번 호출로 신규 사용자가 생성된 것이고,
     *                         {@code false}이면 기존 사용자가 승격되거나 기존 OAuth 연결을 재사용한 것이다
     */
    public record PromoteResponse(
            UUID userId,
            String role,
            String accountState,
            String email,
            String nickname,
            String profileImageUrl,
            UUID guestId,
            Instant promotedAt,
            Instant anonymizedAt,
            Instant lastActiveAt,
            OffsetDateTime createdAt,
            boolean wasNewlyCreated
    ) {

        /**
         * {@link PromoteResult}로부터 승격 응답 DTO를 생성한다.
         *
         * @param result 서비스 계층의 promote 결과
         * @return 응답 DTO
         */
        public static PromoteResponse from(PromoteResult result) {
            User user = result.user();
            return new PromoteResponse(
                user.getId(),
                user.getRole() != null ? user.getRole().name() : null,
                user.getAccountState().name(),
                user.getEmail(),
                user.getNickname(),
                user.getProfileImageUrl(),
                user.getGuestId(),
                user.getPromotedAt(),
                user.getAnonymizedAt(),
                user.getLastActiveAt(),
                user.getCreatedAt(),
                result.wasNewlyCreated()
            );
        }
    }
}
