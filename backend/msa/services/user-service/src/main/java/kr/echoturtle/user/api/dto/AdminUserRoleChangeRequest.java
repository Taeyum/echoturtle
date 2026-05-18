package kr.echoturtle.user.api.dto;

import jakarta.validation.constraints.NotNull;
import kr.echoturtle.user.domain.UserRole;

/**
 * 관리자 역할 변경 요청 DTO.
 *
 * <p>PATCH /api/v1/admin/users/{userId}/role 요청 본문.</p>
 *
 * @param newRole 변경할 역할 (null 금지, UserRole enum 유효성 검증)
 * @since 2026-05-19
 */
public record AdminUserRoleChangeRequest(
        @NotNull(message = "newRole 은 필수입니다.")
        UserRole newRole
) {}
