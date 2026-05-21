package kr.echoturtle.auth.application.dto;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * OAuth 로그인 성공 후 반환하는 세션 응답 DTO.
 *
 * <p>Refresh Token 은 Cookie 단독 채널로 전달되므로 응답 body 에 포함하지 않는다.
 * Access Token 은 body 유지 — 메모리 + Bearer 헤더의 유일한 전달 경로이다.</p>
 *
 * <p>{@code user} 필드는 monolithic-app {@code AuthSessionResponse.user} 와 동일 shape 으로
 * frontend 가 store hydration 시 닉네임 / 이메일 / 프로필 이미지를 즉시 사용할 수 있도록 한다.
 * 별도 {@code GET /api/v1/users/me} round-trip 없이 callback 응답 한 번으로 store 가 fresh 상태가 된다.</p>
 *
 * @param userId                 사용자 ID
 * @param user                   사용자 상세 정보 (monolithic parity)
 * @param accessToken            발급된 Access JWT (body 유지)
 * @param tokenType              토큰 타입 (항상 "Bearer")
 * @param expiresIn              Access Token 유효 시간(초)
 * @param isNewUser              신규 가입 여부
 * @param signupStatus           가입 상태 — canonical: REGISTERED | GUEST | PROFILE_SETUP_REQUIRED (user-service domain 정합)
 * @param requiredActions        클라이언트가 완료해야 하는 액션 목록
 * @param profile                OAuth provider 로부터 조회한 프로필 정보
 * @param invalidateGuestSession 게스트 세션 쿠키를 만료시켜야 하는지 여부
 * @since 2026-05-10
 */
public record AuthSessionResponse(
        UUID userId,
        UserResponse user,
        String accessToken,
        String tokenType,
        long expiresIn,
        boolean isNewUser,
        String signupStatus,
        List<String> requiredActions,
        OAuthProfile profile,
        boolean invalidateGuestSession
) {

    /**
     * OAuth provider 로부터 조회한 프로필 요약 정보.
     *
     * @param nickname OAuth 표시 이름
     * @param provider OAuth provider 식별자 (KAKAO/GOOGLE 등)
     * @since 2026-05-10
     */
    public record OAuthProfile(String nickname, String provider) {}

    /**
     * 사용자 상세 응답 — monolithic {@code UserResponse} 와 1:1 호환 shape.
     *
     * <p>frontend 의 {@code AuthSessionResponse.user} 타입과 일치하여 callback 응답만으로
     * zustand store 가 정확한 nickname / email / profileImageUrl 등으로 hydrate 된다.</p>
     *
     * @param id               사용자 ID (UUIDv7)
     * @param accountState     계정 상태 문자열 (GUEST/REGISTERED)
     * @param role             사용자 역할 문자열 (USER/ADMIN, GUEST 이면 null)
     * @param guestId          게스트 세션 ID (GUEST 이면 non-null)
     * @param email            이메일 (REGISTERED 이면 non-null, 익명화 후 null)
     * @param nickname         닉네임 (nullable)
     * @param profileImageUrl  프로필 이미지 URL (nullable)
     * @param promotedAt       REGISTERED 전환 시각 (REGISTERED 이면 non-null)
     * @param anonymizedAt     익명화(탈퇴) 시각 (nullable)
     * @param lastActiveAt     마지막 활동 시각
     * @param createdAt        계정 생성 시각
     * @since 2026-05-20
     */
    public record UserResponse(
            UUID id,
            String accountState,
            String role,
            UUID guestId,
            String email,
            String nickname,
            String profileImageUrl,
            Instant promotedAt,
            Instant anonymizedAt,
            Instant lastActiveAt,
            OffsetDateTime createdAt
    ) {}
}
