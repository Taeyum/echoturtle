package kr.echoturtle.user.api.dto;

import java.util.List;
import java.util.UUID;

/**
 * 관리자 이메일 단건 검색 응답 DTO.
 *
 * <p>SUPER_ADMIN 이 {@code GET /api/v1/admin/users/search?email=...} 를 호출할 때 반환된다.
 * REGISTERED 상태이고 익명화되지 않은 사용자에 한해 현재 역할과 변경 가능한 역할 목록을 노출한다.</p>
 *
 * @param id             사용자 ID
 * @param email          이메일 주소
 * @param currentRole    현재 역할 (예: "USER", "ADMIN", "SUPER_ADMIN")
 * @param availableRoles 현재 역할을 제외한 변경 가능한 역할 목록
 * @since 2026-05-19
 */
public record UserSearchResponse(
        UUID id,
        String email,
        String currentRole,
        List<String> availableRoles
) {}
