package kr.echoturtle.user.api;

import java.util.UUID;
import kr.echoturtle.user.application.UserAdminQueryService;
import kr.echoturtle.user.application.dto.UserAdminDetailResponse;
import kr.echoturtle.user.application.dto.UserAdminListResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 전용 사용자 관리 REST API 엔드포인트를 제공한다.
 *
 * <p>ADMIN 권한을 가진 사용자만 접근할 수 있다.
 * SecurityConfig에서 {@code /api/v1/admin/**} 패턴이 ADMIN 역할로 제한되며,
 * 메서드 레벨 {@code @PreAuthorize}로 이중 검증한다.</p>
 *
 * @since 2026-05-18
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class UserAdminController {

    private final UserAdminQueryService userAdminQueryService;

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
}
