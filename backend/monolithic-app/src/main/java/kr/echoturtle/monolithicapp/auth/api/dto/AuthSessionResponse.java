package kr.echoturtle.monolithicapp.auth.api.dto;

import kr.echoturtle.monolithicapp.user.dto.UserResponse;

import java.util.List;
import java.util.UUID;

/**
 * OAuth 로그인 성공 후 반환하는 세션 응답 DTO.
 *
 * <p>Refresh Token 은 Cookie 단독 채널로 전달되므로 응답 body 에 포함하지 않는다.
 * Access Token 은 ADR-1 출구 형상에 따라 body 유지 — 메모리 + Bearer 헤더의 유일한 전달 경로이다.</p>
 *
 * @param userId                사용자 ID
 * @param user                  사용자 상세 정보
 * @param accessToken           발급된 Access JWT (body 유지 — Access Token 의 유일한 전달 채널)
 * @param tokenType             토큰 타입 (항상 "Bearer")
 * @param expiresIn             Access Token 유효 시간(초)
 * @param isNewUser             신규 가입 여부
 * @param signupStatus          가입 상태 (ACTIVE / PROFILE_SETUP_REQUIRED)
 * @param requiredActions       클라이언트가 완료해야 하는 액션 목록
 * @param profile               OAuth provider로부터 조회한 프로필 정보
 * @param invalidateGuestSession 게스트 세션 쿠키를 만료시켜야 하는지 여부
 * @since 2026-04-23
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
        Profile profile,
        boolean invalidateGuestSession
) {

    /**
     * OAuth provider로부터 조회한 프로필 요약 정보.
     *
     * @param nickname OAuth 표시 이름
     * @param provider OAuth provider 식별자 (KAKAO/GOOGLE 등)
     * @since 2026-04-23
     */
    public record Profile(String nickname, String provider) {}
}
