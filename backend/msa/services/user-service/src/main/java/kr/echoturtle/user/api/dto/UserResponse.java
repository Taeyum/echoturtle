package kr.echoturtle.user.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserRole;

/**
 * 사용자 정보 응답 DTO.
 *
 * <p>monolithic-app의 UserResponse와 필드 구성을 1:1 호환한다.
 * 익명화된 사용자의 email/nickname/profileImageUrl 은 null 로 반환된다.</p>
 *
 * @param id             사용자 ID
 * @param accountState   계정 상태 (GUEST | REGISTERED)
 * @param role           권한 (USER | ADMIN). GUEST 상태에서는 null.
 * @param email          이메일 (GUEST 또는 익명화 사용자는 null)
 * @param nickname       닉네임 (null 허용)
 * @param profileImageUrl 프로필 이미지 URL (null 허용)
 * @param createdAt      생성 시각
 * @since 2026-05-10
 */
public record UserResponse(
        UUID id,
        AccountState accountState,
        UserRole role,
        String email,
        String nickname,
        String profileImageUrl,
        OffsetDateTime createdAt
) {

    /**
     * {@link User} 엔티티로부터 응답 DTO를 생성한다.
     *
     * @param user User 엔티티
     * @return 응답 DTO
     */
    public static UserResponse from(final User user) {
        return new UserResponse(
            user.getId(),
            user.getAccountState(),
            user.getRole(),
            user.getEmail(),
            user.getNickname(),
            user.getProfileImageUrl(),
            user.getCreatedAt()
        );
    }
}
