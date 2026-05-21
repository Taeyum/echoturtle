package kr.echoturtle.monolithicapp.user.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import kr.echoturtle.monolithicapp.user.application.UserAdminService;
import kr.echoturtle.monolithicapp.user.dto.RoleChangeRequest;
import kr.echoturtle.monolithicapp.user.dto.RoleChangeResponse;
import kr.echoturtle.monolithicapp.user.dto.UserSearchResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 관리자 사용자 관리 컨트롤러.
 *
 * <p>클래스 레벨 메서드 보안으로 SUPER_ADMIN 만 호출할 수 있다.
 * 서비스 레이어에서도 requester 의 DB 현재 role 을 재검증한다.</p>
 *
 * @since 2026-05-01
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
@Validated
public class UserAdminController {

    private final UserAdminService userAdminService;

    /**
     * 이메일로 등록 사용자를 단건 검색한다.
     *
     * @param requesterId 인증 사용자 ID
     * @param email       검색할 이메일
     * @return 200 OK + 사용자 역할 정보
     */
    @GetMapping("/search")
    public ResponseEntity<UserSearchResponse> searchByEmail(
            @AuthenticationPrincipal(expression = "userId") final UUID requesterId,
            @RequestParam @NotBlank final String email) {
        return ResponseEntity.ok(this.userAdminService.searchByEmail(requesterId, email));
    }

    /**
     * 대상 사용자의 역할을 변경한다.
     *
     * @param requesterId 인증 사용자 ID
     * @param userId      대상 사용자 ID
     * @param request     역할 변경 요청
     * @return 200 OK + 역할 변경 결과
     */
    @PatchMapping("/{userId}/role")
    public ResponseEntity<RoleChangeResponse> changeRole(
            @AuthenticationPrincipal(expression = "userId") final UUID requesterId,
            @PathVariable final UUID userId,
            @Valid @RequestBody final RoleChangeRequest request) {
        return ResponseEntity.ok(this.userAdminService.changeRole(requesterId, userId, request.newRole()));
    }
}
