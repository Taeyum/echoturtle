package kr.echoturtle.monolithicapp.user.dto;

import java.util.List;
import java.util.UUID;

/**
 * 관리자 사용자 검색 응답 DTO.
 *
 * <p>SUPER_ADMIN 이 이메일로 사용자를 단건 검색할 때 반환된다.
 * REGISTERED 사용자에 대해서만 현재 역할과 변경 가능한 역할 목록을 노출한다.</p>
 *
 * @param id             사용자 ID
 * @param email          이메일 주소
 * @param currentRole    현재 역할
 * @param availableRoles 현재 역할을 제외한 변경 가능한 역할 목록
 * @since 2026-05-01
 */
public record UserSearchResponse(
        UUID id,
        String email,
        String currentRole,
        List<String> availableRoles
) {
}
