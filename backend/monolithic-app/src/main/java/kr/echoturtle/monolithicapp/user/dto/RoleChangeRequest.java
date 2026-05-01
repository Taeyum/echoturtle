package kr.echoturtle.monolithicapp.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 관리자 역할 변경 요청 DTO.
 *
 * <p>SUPER_ADMIN 이 다른 사용자의 역할을 변경할 때 사용한다.
 * API 경계에서는 domain enum 을 직접 노출하지 않고 문자열로 받는다.</p>
 *
 * @param newRole 변경할 새 역할 (USER / ADMIN / SUPER_ADMIN)
 * @since 2026-05-01
 */
public record RoleChangeRequest(
        @NotBlank(message = "newRole 은 필수입니다")
        @Pattern(regexp = "USER|ADMIN|SUPER_ADMIN", message = "newRole 은 USER, ADMIN, SUPER_ADMIN 중 하나여야 합니다")
        String newRole
) {
}
