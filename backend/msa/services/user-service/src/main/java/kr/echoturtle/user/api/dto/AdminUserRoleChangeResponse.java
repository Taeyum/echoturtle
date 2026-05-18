package kr.echoturtle.user.api.dto;

import java.util.UUID;
import kr.echoturtle.user.application.dto.AdminUserRoleChangeResult;

/**
 * 관리자 역할 변경 응답 DTO.
 *
 * <p>PATCH /api/v1/admin/users/{userId}/role 응답 본문.
 * ADR-970 §Phase 2 Response: id, email, previousRole, newRole, refreshTokenRevocationRequested.</p>
 *
 * @param id                           변경된 사용자 ID
 * @param email                        변경된 사용자 이메일
 * @param previousRole                 변경 전 역할
 * @param newRole                      변경 후 역할
 * @param refreshTokenRevocationRequested RT revoke 동기 호출 시도 여부
 * @since 2026-05-19
 */
public record AdminUserRoleChangeResponse(
        UUID id,
        String email,
        String previousRole,
        String newRole,
        boolean refreshTokenRevocationRequested
) {

    /**
     * AdminUserRoleChangeResult 를 응답 DTO 로 변환한다.
     *
     * @param result 서비스 처리 결과
     * @return 응답 DTO
     * @since 2026-05-19
     */
    public static AdminUserRoleChangeResponse from(final AdminUserRoleChangeResult result) {
        return new AdminUserRoleChangeResponse(
                result.targetUserId(),
                result.email(),
                result.previousRole().name(),
                result.newRole().name(),
                result.refreshTokenRevocationRequested()
        );
    }
}
