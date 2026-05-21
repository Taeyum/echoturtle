package kr.echoturtle.user.api.internal.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * 게스트 자격 흡수 요청 DTO.
 *
 * <p>auth-service가 {@code POST /internal/users/{userId}/claim-guest}를 호출할 때 사용한다.</p>
 *
 * @param guestId 흡수 대상 게스트 사용자 ID
 * @since 2026-05-19
 */
public record ClaimGuestRequest(
        @NotNull UUID guestId
) {
}
