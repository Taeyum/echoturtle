package kr.echoturtle.user.api.internal.dto;

import java.util.UUID;
import kr.echoturtle.user.application.UserClaimService.ClaimResult;

/**
 * 게스트 자격 흡수 응답 DTO.
 *
 * <p>auth-service {@code WebClientUserServiceClient.ClaimGuestResponse}와 field 구성이 동일해야 한다.</p>
 *
 * @param userId                 자격을 흡수한 등록 사용자 ID
 * @param claimedGuestId         흡수된 게스트 사용자 ID
 * @param invalidateGuestSession GUEST_SESSION 쿠키를 만료시켜야 하는지 여부
 * @since 2026-05-19
 */
public record ClaimGuestResponse(
        UUID userId,
        UUID claimedGuestId,
        boolean invalidateGuestSession
) {

    /**
     * {@link ClaimResult}로부터 응답 DTO를 생성한다.
     *
     * @param result 서비스 계층의 claim 결과
     * @return 응답 DTO
     */
    public static ClaimGuestResponse from(final ClaimResult result) {
        return new ClaimGuestResponse(
                result.userId(),
                result.claimedGuestId(),
                result.invalidateGuestSession()
        );
    }
}
