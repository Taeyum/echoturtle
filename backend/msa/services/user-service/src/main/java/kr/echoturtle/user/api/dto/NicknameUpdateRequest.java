package kr.echoturtle.user.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 닉네임 변경 요청 DTO.
 *
 * @param nickname 변경할 닉네임 (필수, 1~64자)
 * @since 2026-05-10
 */
public record NicknameUpdateRequest(
        @NotBlank(message = "닉네임을 입력해주세요.")
        @Size(min = 1, max = 64, message = "닉네임은 1~64자 사이여야 합니다.")
        String nickname
) {}
