package kr.echoturtle.user.api.dto;

import jakarta.validation.constraints.Size;

/**
 * 프로필 수정 요청 DTO.
 *
 * <p>nickname과 profileImageUrl 모두 nullable로 partial update를 지원한다.
 * null로 전달된 필드는 기존 값을 유지한다.</p>
 *
 * @param nickname        변경할 닉네임 (null이면 기존 값 유지, 최대 50자)
 * @param profileImageUrl 변경할 프로필 이미지 URL 또는 data URL (null이면 기존 값 유지)
 * @since 2026-05-17
 */
public record ProfileUpdateRequest(
        @Size(max = 50, message = "닉네임은 최대 50자까지 입력할 수 있습니다.")
        String nickname,
        String profileImageUrl
) {}
