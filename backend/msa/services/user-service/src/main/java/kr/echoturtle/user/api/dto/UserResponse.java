package kr.echoturtle.user.api.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.user.domain.User;

/**
 * 사용자 정보 응답 DTO.
 *
 * <p>monolithic-app의 UserResponse와 1:1 호환되는 필드 구성을 유지한다.</p>
 *
 * @param id           사용자 ID
 * @param accountState 계정 상태 (GUEST | REGISTERED)
 * @param role         권한 (USER | ADMIN)
 * @param nickname     닉네임 (nullable)
 * @param createdAt    생성 시각
 * @since 2026-05-10
 */
public record UserResponse(
        UUID id,
        String accountState,
        String role,
        String nickname,
        OffsetDateTime createdAt
) {

    /**
     * {@link User} 엔티티로부터 응답 DTO를 생성한다.
     *
     * @param user User 엔티티
     * @return 응답 DTO
     */
    public static UserResponse from(User user) {
        return new UserResponse(
            user.getId(),
            user.getAccountState().name(),
            user.getRole().name(),
            user.getNickname(),
            user.getCreatedAt()
        );
    }
}
