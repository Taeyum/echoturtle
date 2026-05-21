package kr.echoturtle.monolithicapp.user.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 사용자 프로필 수정 응답 DTO.
 *
 * <p>{@code PATCH /api/v1/users/me} 성공 시 반환된다.</p>
 *
 * @param id        사용자 ID
 * @param nickname        변경된 닉네임
 * @param profileImageUrl 변경된 프로필 이미지 URL 또는 data URL
 * @param updatedAt       변경 시각 (JPA Auditing {@code updatedAt})
 * @since 2026-04-23
 */
public record ProfileUpdateResponse(
        UUID id,
        String nickname,
        String profileImageUrl,
        OffsetDateTime updatedAt
) {}
