package kr.echoturtle.user.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.user.domain.User;

/**
 * 프로필 수정 응답 DTO.
 *
 * <p>monolithic-app의 ProfileUpdateResponse와 필드 구성을 1:1 호환한다.
 * {@link User} 엔티티의 {@code updatedAt}은 {@link kr.echoturtle.common.domain.BaseEntity}에서 제공한다.</p>
 *
 * @param id              사용자 ID
 * @param nickname        변경 후 닉네임 (null 허용)
 * @param profileImageUrl 변경 후 프로필 이미지 URL (null 허용)
 * @param updatedAt       최종 수정 시각
 * @since 2026-05-17
 */
public record ProfileUpdateResponse(
        UUID id,
        String nickname,
        String profileImageUrl,
        OffsetDateTime updatedAt
) {

    /**
     * {@link User} 엔티티로부터 응답 DTO를 생성한다.
     *
     * @param user 수정된 User 엔티티
     * @return 프로필 수정 응답 DTO
     */
    public static ProfileUpdateResponse from(final User user) {
        return new ProfileUpdateResponse(
            user.getId(),
            user.getNickname(),
            user.getProfileImageUrl(),
            user.getUpdatedAt()
        );
    }
}
