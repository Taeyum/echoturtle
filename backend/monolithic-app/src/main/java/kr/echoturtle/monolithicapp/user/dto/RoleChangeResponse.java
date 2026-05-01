package kr.echoturtle.monolithicapp.user.dto;

import java.util.UUID;

/**
 * 관리자 역할 변경 성공 응답 DTO.
 *
 * <p>{@code refreshTokenRevocationRequested} 는 Refresh Token 폐기 완료가 아니라
 * 트랜잭션 commit 이후 폐기 요청이 등록되었음을 의미한다.</p>
 *
 * @param id                               대상 사용자 ID
 * @param email                            대상 사용자 이메일
 * @param previousRole                     변경 직전 역할
 * @param newRole                          변경 후 역할
 * @param refreshTokenRevocationRequested  Refresh Token 폐기 요청 등록 여부
 * @since 2026-05-01
 */
public record RoleChangeResponse(
        UUID id,
        String email,
        String previousRole,
        String newRole,
        boolean refreshTokenRevocationRequested
) {
}
