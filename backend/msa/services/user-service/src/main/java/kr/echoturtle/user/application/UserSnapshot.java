package kr.echoturtle.user.application;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.user.domain.User;

/**
 * auth-service 내부 호출용 사용자 스냅샷 DTO.
 *
 * <p>JWT 갱신 시 role/accountState의 신뢰 출처(SoT)를 user-service DB에서 제공한다.
 * {@link kr.echoturtle.user.api.internal.UserInternalController}의 응답 contract와 일치한다.</p>
 *
 * @param userId       사용자 ID
 * @param role         사용자 역할 (GUEST 상태이면 null)
 * @param accountState 계정 상태 (GUEST | REGISTERED)
 * @param anonymizedAt 익명화 시각 (활성 사용자이면 null)
 * @since 2026-05-16
 */
public record UserSnapshot(
        UUID userId,
        String role,
        String accountState,
        OffsetDateTime anonymizedAt
) {

    /**
     * {@link User} 엔티티로부터 스냅샷 DTO를 생성한다.
     *
     * @param user 조회된 User 엔티티
     * @return 스냅샷 DTO
     */
    public static UserSnapshot from(User user) {
        return new UserSnapshot(
            user.getId(),
            user.getRole() != null ? user.getRole().name() : null,
            user.getAccountState().name(),
            user.getAnonymizedAt() != null
                ? OffsetDateTime.ofInstant(user.getAnonymizedAt(),
                    java.time.ZoneOffset.UTC)
                : null
        );
    }
}
