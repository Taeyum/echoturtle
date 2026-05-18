package kr.echoturtle.auth.application.dto;

import java.util.UUID;

/**
 * 게스트 자격 흡수 응답 DTO.
 *
 * <p>auth-service application 계층과 API 계층 간 계약을 표현한다.</p>
 *
 * @param userId                 자격을 흡수한 등록 사용자 ID
 * @param claimedGuestId         흡수된 게스트 사용자 ID (쿠키가 없거나 이미 흡수된 경우 null)
 * @param invalidateGuestSession GUEST_SESSION 쿠키를 만료시켜야 하는지 여부
 * @since 2026-05-19
 */
public record ClaimResponse(
        UUID userId,
        UUID claimedGuestId,
        boolean invalidateGuestSession
) {
}
