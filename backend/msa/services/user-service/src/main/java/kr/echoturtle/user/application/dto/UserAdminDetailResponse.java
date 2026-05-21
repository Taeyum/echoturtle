package kr.echoturtle.user.application.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 관리자 전용 사용자 상세 응답 DTO.
 *
 * <p>민감 필드(password, refreshToken 등)는 포함하지 않는다.
 * {@code updatedAt}은 BaseEntity의 수정 시각이며,
 * {@code lastLoginAt}은 User.lastActiveAt을 반환한다.</p>
 *
 * @param userId      사용자 ID
 * @param email       이메일 (익명화된 사용자는 null)
 * @param nickname    닉네임 (익명화된 사용자는 null)
 * @param role        권한 (GUEST 상태는 null)
 * @param status      계정 상태 (GUEST | REGISTERED)
 * @param createdAt   생성 시각
 * @param updatedAt   마지막 수정 시각
 * @param lastLoginAt 마지막 활동 시각 ({@link kr.echoturtle.user.domain.User#getLastActiveAt()})
 * @since 2026-05-18
 */
public record UserAdminDetailResponse(
        UUID userId,
        String email,
        String nickname,
        String role,
        String status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime lastLoginAt
) {}
