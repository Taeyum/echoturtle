package kr.echoturtle.monolithicapp.user.dto;

import jakarta.validation.constraints.Size;

/**
 * 사용자 프로필 수정 요청 DTO.
 *
 * <p>{@code PATCH /api/v1/users/me} 요청 본문으로 사용된다.
 * 현재는 nickname만 수정 가능하다.</p>
 *
 * @param nickname 변경할 닉네임 (최대 50자, nullable이면 변경 없음)
 * @since 2026-04-23
 */
public record ProfileUpdateRequest(
        @Size(max = 50) String nickname
) {}
