package kr.echoturtle.user.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.user.api.dto.AdminUserRoleChangeRequest;
import kr.echoturtle.user.api.dto.AdminUserRoleChangeResponse;
import kr.echoturtle.user.api.dto.UserSearchResponse;
import kr.echoturtle.user.application.AdminUserRoleService;
import kr.echoturtle.user.application.UserAdminQueryService;
import kr.echoturtle.user.application.dto.AdminUserRoleChangeResult;
import kr.echoturtle.user.application.dto.UserAdminDetailResponse;
import kr.echoturtle.user.application.dto.UserAdminListResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

/**
 * 관리자 전용 사용자 관리 REST API 엔드포인트를 제공한다.
 *
 * <p>ADMIN/SUPER_ADMIN 권한을 가진 사용자가 접근할 수 있다.
 * SecurityConfig 에서 {@code /api/v1/admin/**} 패턴이 ADMIN/SUPER_ADMIN 역할로 제한되며,
 * 역할 변경 endpoint 는 메서드 레벨 {@code @PreAuthorize("hasRole('SUPER_ADMIN')")} 로 추가 제한한다.</p>
 *
 * @since 2026-05-18
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class UserAdminController {

    private final UserAdminQueryService userAdminQueryService;
    private final AdminUserRoleService adminUserRoleService;

    /**
     * 관리자 전용 사용자 목록을 페이지로 조회한다.
     *
     * <p>sort 필드는 {@code createdAt}, {@code nickname}, {@code email}만 허용한다.
     * 허용되지 않은 필드 요청 시 400 ProblemDetail을 반환한다.
     * size가 100을 초과하면 100으로 clamp 된다.
     * search가 있으면 nickname 또는 email에 대해 LIKE 검색을 수행한다.</p>
     *
     * @param pageable 페이징 정보 (기본 page=0, size=20, sort=createdAt,desc)
     * @param search   닉네임 또는 이메일 검색어 (선택)
     * @return 사용자 목록 페이지 응답
     */
    @GetMapping
    public ResponseEntity<UserAdminListResponse> listUsers(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable,
            @RequestParam(required = false) String search) {
        UserAdminListResponse response = this.userAdminQueryService.listUsers(pageable, search);
        return ResponseEntity.ok(response);
    }

    /**
     * 이메일로 REGISTERED 활성 사용자를 단건 검색한다.
     *
     * <p>SUPER_ADMIN 만 호출 가능하다. 대소문자를 구분하지 않고 조회하며,
     * GUEST 또는 익명화된 사용자는 검색 대상에서 제외한다.
     * monolithic {@code GET /api/v1/admin/users/search} 와 contract 동일.</p>
     *
     * @param email 검색할 이메일 (공백 불가)
     * @return 200 OK + {@link UserSearchResponse} (없으면 404 ProblemDetail)
     * @throws kr.echoturtle.common.web.BusinessException 검색 대상이 없으면 USER_NOT_FOUND
     * @since 2026-05-19
     */
    @GetMapping("/search")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<UserSearchResponse> searchByEmail(
            @RequestParam @NotBlank final String email) {
        return ResponseEntity.ok(this.userAdminQueryService.searchByEmail(email));
    }

    /**
     * 관리자 전용 사용자 상세 정보를 조회한다.
     *
     * @param userId 조회할 사용자 ID
     * @return 사용자 상세 응답 (존재하지 않으면 404 ProblemDetail)
     */
    @GetMapping("/{userId}")
    public ResponseEntity<UserAdminDetailResponse> getUser(@PathVariable UUID userId) {
        UserAdminDetailResponse response = this.userAdminQueryService.getUser(userId);
        return ResponseEntity.ok(response);
    }

    /**
     * 대상 사용자의 역할을 변경한다.
     *
     * <p>SUPER_ADMIN 만 호출 가능하다. actor DB revalidation, 마지막 SUPER_ADMIN 보호,
     * 동시성 직렬화(advisory lock) 를 포함한다.
     * 트랜잭션 commit 후 auth-service RT revoke 동기 호출을 시도한다.</p>
     *
     * @param userId  역할 변경 대상 사용자 ID
     * @param request 변경할 역할 요청 본문
     * @param actor   요청 actor principal (SecurityContext 주입)
     * @return 역할 변경 결과 응답
     * @throws kr.echoturtle.common.web.BusinessException 검증 실패 시 도메인 에러 코드
     */
    @PatchMapping("/{userId}/role")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<AdminUserRoleChangeResponse> changeUserRole(
            @PathVariable UUID userId,
            @Valid @RequestBody AdminUserRoleChangeRequest request,
            @AuthenticationPrincipal UserPrincipal actor
    ) {
        AdminUserRoleChangeResult result = this.adminUserRoleService.changeRole(
                actor.userId(),
                userId,
                request.newRole()
        );
        return ResponseEntity.ok(AdminUserRoleChangeResponse.from(result));
    }
}
