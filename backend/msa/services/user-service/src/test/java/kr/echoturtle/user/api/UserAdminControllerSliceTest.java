package kr.echoturtle.user.api;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.user.api.dto.UserSearchResponse;
import kr.echoturtle.user.application.AdminUserErrorCode;
import kr.echoturtle.user.application.AdminUserRoleService;
import kr.echoturtle.user.application.UserAdminQueryService;
import kr.echoturtle.user.application.UserErrorCode;
import kr.echoturtle.user.application.dto.AdminUserRoleChangeResult;
import kr.echoturtle.user.application.dto.UserAdminDetailResponse;
import kr.echoturtle.user.application.dto.UserAdminListResponse;
import kr.echoturtle.user.config.SecurityConfig;
import kr.echoturtle.user.domain.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserAdminController} 슬라이스 테스트.
 *
 * <p>ADMIN 인가 검증(401/403), 목록 조회 Happy/Edge/Negative 케이스,
 * 단건 상세 조회 Happy/Negative 케이스를 검증한다.
 * X-User-Id + X-User-Role 헤더 기반 Gateway 인증을 시뮬레이션한다.</p>
 *
 * @since 2026-05-18
 */
@WebMvcTest(UserAdminController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class, GlobalExceptionHandler.class})
@MockitoBean(types = JpaMetamodelMappingContext.class)
@DisplayName("UserAdminController 슬라이스 테스트")
class UserAdminControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAdminQueryService userAdminQueryService;

    @MockitoBean
    private AdminUserRoleService adminUserRoleService;

    // ─── 공통 픽스처 ────────────────────────────────────────────────────────────

    private static final UUID ADMIN_USER_ID = UUID.randomUUID();
    private static final UUID TARGET_USER_ID = UUID.randomUUID();

    private UserAdminListResponse emptyListResponse() {
        return new UserAdminListResponse(List.of(), 0, 20, 0L, 0);
    }

    private UserAdminListResponse singleEntryResponse() {
        UserAdminListResponse.Entry entry = new UserAdminListResponse.Entry(
            TARGET_USER_ID, "test@example.com", "테스트유저", "USER", "REGISTERED",
            OffsetDateTime.now()
        );
        return new UserAdminListResponse(List.of(entry), 0, 20, 1L, 1);
    }

    private UserAdminDetailResponse sampleDetailResponse() {
        return new UserAdminDetailResponse(
            TARGET_USER_ID,
            "test@example.com",
            "테스트유저",
            "USER",
            "REGISTERED",
            OffsetDateTime.now(),
            OffsetDateTime.now(),
            OffsetDateTime.now()
        );
    }

    // ─── GET /api/v1/admin/users ─────────────────────────────────────────────

    @Nested
    @DisplayName("GET /api/v1/admin/users")
    class ListUsers {

        @Test
        @DisplayName("Happy: ADMIN 인증 + 기본 페이징 → 200 + entries 목록 반환")
        void happy_admin인증_기본페이징_200() throws Exception {
            when(userAdminQueryService.listUsers(any(), isNull()))
                .thenReturn(singleEntryResponse());

            mockMvc.perform(get("/api/v1/admin/users")
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isArray())
                .andExpect(jsonPath("$.entries[0].userId").value(TARGET_USER_ID.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
        }

        @Test
        @DisplayName("Negative: 인증 헤더 없음 → 401")
        void negative_인증없음_401() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Negative: USER 역할로 접근 → 403 ProblemDetail")
        void negative_user역할_403() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users")
                    .header("X-User-Id", UUID.randomUUID().toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"));
        }

        @Test
        @DisplayName("Edge: search 파라미터 있으면 서비스에 search 값으로 전달된다")
        void edge_search파라미터_서비스전달() throws Exception {
            when(userAdminQueryService.listUsers(any(), eq("홍길동")))
                .thenReturn(emptyListResponse());

            mockMvc.perform(get("/api/v1/admin/users")
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .param("search", "홍길동")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        }

        @Test
        @DisplayName("Negative: 허용되지 않은 sort 필드 → 400 ProblemDetail")
        void negative_허용되지않은sort_400() throws Exception {
            when(userAdminQueryService.listUsers(any(), isNull()))
                .thenThrow(new BusinessException(UserErrorCode.INVALID_SORT_FIELD));

            mockMvc.perform(get("/api/v1/admin/users")
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .param("sort", "invalidField,desc")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Edge: size=200 요청 → 서비스가 clamp 처리 후 200 반환")
        void edge_size200_clamp후200() throws Exception {
            when(userAdminQueryService.listUsers(any(), isNull()))
                .thenReturn(emptyListResponse());

            mockMvc.perform(get("/api/v1/admin/users")
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .param("size", "200")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Edge: search 파라미터 없으면 null로 서비스에 전달된다 (전체 조회)")
        void edge_search없음_전체조회() throws Exception {
            when(userAdminQueryService.listUsers(any(), isNull()))
                .thenReturn(emptyListResponse());

            mockMvc.perform(get("/api/v1/admin/users")
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isArray());
        }
    }

    // ─── PATCH /api/v1/admin/users/{userId}/role ────────────────────────────

    @Nested
    @DisplayName("PATCH /api/v1/admin/users/{userId}/role")
    class PatchUserRole {

        @Test
        @DisplayName("Happy: SUPER_ADMIN 인증 + 유효한 요청 → 200 + 역할 변경 결과 반환")
        void happy_superAdmin인증_유효요청_200() throws Exception {
            final AdminUserRoleChangeResult result = new AdminUserRoleChangeResult(
                    TARGET_USER_ID, "target@example.com", UserRole.ADMIN, UserRole.SUPER_ADMIN, true
            );
            when(adminUserRoleService.changeRole(any(), eq(TARGET_USER_ID), eq(UserRole.SUPER_ADMIN)))
                    .thenReturn(result);

            mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_USER_ID)
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"newRole\":\"SUPER_ADMIN\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(TARGET_USER_ID.toString()))
                    .andExpect(jsonPath("$.previousRole").value("ADMIN"))
                    .andExpect(jsonPath("$.newRole").value("SUPER_ADMIN"))
                    .andExpect(jsonPath("$.refreshTokenRevocationRequested").value(true));
        }

        @Test
        @DisplayName("Negative: ADMIN 역할로 접근 → 403 (SUPER_ADMIN 전용)")
        void negative_admin역할_403() throws Exception {
            mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_USER_ID)
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"newRole\":\"USER\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Negative: 인증 헤더 없음 → 401")
        void negative_인증없음_401() throws Exception {
            mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_USER_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"newRole\":\"ADMIN\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Negative: newRole 필드 없음 → 400 (validation)")
        void negative_newRole없음_400() throws Exception {
            mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_USER_ID)
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: 마지막 SUPER_ADMIN 강등 시도 → 403 ADMIN_USER_004")
        void negative_마지막SuperAdmin강등_403() throws Exception {
            when(adminUserRoleService.changeRole(any(), eq(TARGET_USER_ID), eq(UserRole.ADMIN)))
                    .thenThrow(new BusinessException(AdminUserErrorCode.ADMIN_USER_004));

            mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_USER_ID)
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"newRole\":\"ADMIN\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Negative: 자기 자신 변경 시도 → 403 ADMIN_USER_001")
        void negative_자기자신변경_403() throws Exception {
            when(adminUserRoleService.changeRole(any(), eq(ADMIN_USER_ID), eq(UserRole.ADMIN)))
                    .thenThrow(new BusinessException(AdminUserErrorCode.ADMIN_USER_001));

            mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", ADMIN_USER_ID)
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"newRole\":\"ADMIN\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Negative: 대상 사용자 없음 → 404 ADMIN_USER_006")
        void negative_사용자없음_404() throws Exception {
            final UUID unknownId = UUID.randomUUID();
            when(adminUserRoleService.changeRole(any(), eq(unknownId), eq(UserRole.ADMIN)))
                    .thenThrow(new BusinessException(AdminUserErrorCode.ADMIN_USER_006));

            mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", unknownId)
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"newRole\":\"ADMIN\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isNotFound());
        }
    }

    // ─── GET /api/v1/admin/users/search ─────────────────────────────────────

    @Nested
    @DisplayName("GET /api/v1/admin/users/search")
    class SearchByEmail {

        @Test
        @DisplayName("Happy: SUPER_ADMIN 인증 + 유효한 email → 200 + UserSearchResponse 반환")
        void happy_superAdmin인증_유효email_200() throws Exception {
            final UserSearchResponse response = new UserSearchResponse(
                    TARGET_USER_ID,
                    "target@example.com",
                    "USER",
                    List.of("ADMIN", "SUPER_ADMIN")
            );
            when(userAdminQueryService.searchByEmail("target@example.com"))
                    .thenReturn(response);

            mockMvc.perform(get("/api/v1/admin/users/search")
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .param("email", "target@example.com")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(TARGET_USER_ID.toString()))
                    .andExpect(jsonPath("$.email").value("target@example.com"))
                    .andExpect(jsonPath("$.currentRole").value("USER"))
                    .andExpect(jsonPath("$.availableRoles").isArray())
                    .andExpect(jsonPath("$.availableRoles.length()").value(2));
        }

        @Test
        @DisplayName("Negative: 이메일 파라미터 없음 → 400 ProblemDetail")
        void negative_email파라미터없음_400() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users/search")
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: 이메일 파라미터가 공백 → 400 (NotBlank 검증)")
        void negative_email공백_400() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users/search")
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .param("email", "   ")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 이메일 → 404 ProblemDetail")
        void negative_존재하지않는email_404() throws Exception {
            when(userAdminQueryService.searchByEmail("unknown@example.com"))
                    .thenThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

            mockMvc.perform(get("/api/v1/admin/users/search")
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .param("email", "unknown@example.com")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Negative: ADMIN 역할로 호출 → 403 (SUPER_ADMIN 전용)")
        void negative_admin역할_403() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users/search")
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .param("email", "target@example.com")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Negative: 인증 헤더 없음 → 401")
        void negative_인증없음_401() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users/search")
                            .param("email", "target@example.com")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Edge: currentRole 이 SUPER_ADMIN 이면 availableRoles 가 USER/ADMIN 두 항목이다")
        void edge_currentRole이SUPER_ADMIN_availableRoles_2개() throws Exception {
            final UserSearchResponse response = new UserSearchResponse(
                    TARGET_USER_ID,
                    "superadmin@example.com",
                    "SUPER_ADMIN",
                    List.of("USER", "ADMIN")
            );
            when(userAdminQueryService.searchByEmail("superadmin@example.com"))
                    .thenReturn(response);

            mockMvc.perform(get("/api/v1/admin/users/search")
                            .header("X-User-Id", ADMIN_USER_ID.toString())
                            .header("X-User-Role", "SUPER_ADMIN")
                            .header("X-Account-State", "REGISTERED")
                            .param("email", "superadmin@example.com")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.currentRole").value("SUPER_ADMIN"))
                    .andExpect(jsonPath("$.availableRoles.length()").value(2));
        }
    }

    // ─── GET /api/v1/admin/users/{userId} ────────────────────────────────────

    @Nested
    @DisplayName("GET /api/v1/admin/users/{userId}")
    class GetUser {

        @Test
        @DisplayName("Happy: ADMIN 인증 + 유효한 userId → 200 + 사용자 상세 반환")
        void happy_admin인증_유효userId_200() throws Exception {
            when(userAdminQueryService.getUser(eq(TARGET_USER_ID)))
                .thenReturn(sampleDetailResponse());

            mockMvc.perform(get("/api/v1/admin/users/{userId}", TARGET_USER_ID)
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(TARGET_USER_ID.toString()))
                .andExpect(jsonPath("$.email").value("test@example.com"))
                .andExpect(jsonPath("$.nickname").value("테스트유저"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.status").value("REGISTERED"));
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 userId → 404 ProblemDetail")
        void negative_존재하지않는userId_404() throws Exception {
            UUID unknownId = UUID.randomUUID();
            when(userAdminQueryService.getUser(eq(unknownId)))
                .thenThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

            mockMvc.perform(get("/api/v1/admin/users/{userId}", unknownId)
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Negative: 인증 헤더 없음 → 401")
        void negative_인증없음_401() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users/{userId}", TARGET_USER_ID)
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Negative: UUID 형식이 아닌 userId → 400 ProblemDetail")
        void negative_uuid형식아닌userId_400() throws Exception {
            mockMvc.perform(get("/api/v1/admin/users/not-a-uuid")
                    .header("X-User-Id", ADMIN_USER_ID.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }
    }
}
