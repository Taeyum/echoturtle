package kr.echoturtle.user.application.dto;

import java.util.UUID;
import kr.echoturtle.user.domain.UserRole;

/**
 * 관리자 역할 변경 처리 결과 레코드.
 *
 * <p>AdminUserRoleService.changeRole() 의 반환 값으로 컨트롤러가 응답 DTO 를 구성하는 데 사용한다.</p>
 *
 * @param targetUserId                 역할이 변경된 사용자 ID
 * @param email                        대상 사용자 이메일
 * @param previousRole                 변경 전 역할
 * @param newRole                      변경 후 역할
 * @param refreshTokenRevocationRequested RT revoke 동기 호출 시도 여부
 * @since 2026-05-19
 */
public record AdminUserRoleChangeResult(
        UUID targetUserId,
        String email,
        UserRole previousRole,
        UserRole newRole,
        boolean refreshTokenRevocationRequested
) {}
