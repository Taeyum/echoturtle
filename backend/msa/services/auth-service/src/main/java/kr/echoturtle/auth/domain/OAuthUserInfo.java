package kr.echoturtle.auth.domain;

/**
 * OAuth provider 로부터 조회한 사용자 정보를 담는 record.
 *
 * <p>{@code email} 과 {@code profileImageUrl} 은 사용자 동의 여부에 따라 null 일 수 있다.</p>
 *
 * @param provider        OAuth provider 식별자 (KAKAO/GOOGLE)
 * @param externalId      provider 측 사용자 ID
 * @param email           이메일 주소 (nullable)
 * @param nickname        닉네임 (nullable)
 * @param profileImageUrl 프로필 이미지 URL (nullable)
 * @since 2026-05-10
 */
public record OAuthUserInfo(
        String provider,
        String externalId,
        String email,
        String nickname,
        String profileImageUrl
) {}
