package kr.echoturtle.auth.infrastructure.user;

import java.util.UUID;

/**
 * user-service claim-guest 호출 결과 컨텍스트.
 *
 * <p>auth-service 가 GUEST_SESSION 쿠키 만료 여부를 결정하기 위해 사용한다.</p>
 *
 * @param userId                 자격을 흡수한 등록 사용자 ID
 * @param claimedGuestId         흡수된 게스트 사용자 ID (이미 흡수된 경우 null)
 * @param invalidateGuestSession GUEST_SESSION 쿠키를 만료시켜야 하는지 여부
 * @since 2026-05-19
 */
public record ClaimResultContext(
        UUID userId,
        UUID claimedGuestId,
        boolean invalidateGuestSession
) {
}
