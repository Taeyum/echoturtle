package kr.echoturtle.monolithicapp.auth.application;

/**
 * OAuth provider로부터 조회한 사용자 정보를 담는 record.
 *
 * <p>{@code email}과 {@code profileImageUrl}은 사용자 동의 여부에 따라 null일 수 있다.</p>
 *
 * @param provider        OAuth provider 식별자 (KAKAO/GOOGLE)
 * @param externalId      provider 측 사용자 ID
 * @param email           이메일 주소 (nullable)
 * @param displayName     표시 이름 (nickname/name)
 * @param profileImageUrl 프로필 이미지 URL (nullable)
 * @since 2026-04-23
 */
public record OAuthUserInfo(
        String provider,
        String externalId,
        String email,
        String displayName,
        String profileImageUrl
) {}
