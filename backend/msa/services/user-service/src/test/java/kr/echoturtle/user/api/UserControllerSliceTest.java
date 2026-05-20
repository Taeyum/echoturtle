package kr.echoturtle.user.api;

import java.time.OffsetDateTime;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.user.application.NicknameAvailabilityService;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.application.UserErrorCode;
import kr.echoturtle.user.application.UserProfileService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.api.dto.ProfileUpdateResponse;
import kr.echoturtle.user.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserRole;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserController} 슬라이스 테스트.
 *
 * <p>닉네임 사용 가능 여부 확인 및 프로필 수정 endpoint의 Happy/Edge/Negative 케이스를 검증한다.
 * X-User-Id 헤더 기반 Gateway 인증을 시뮬레이션한다.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class, GlobalExceptionHandler.class})
@MockitoBean(types = JpaMetamodelMappingContext.class)
@DisplayName("UserController 슬라이스 테스트")
class UserControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserQueryService userQueryService;

    @MockitoBean
    private UserCommandService userCommandService;

    @MockitoBean
    private NicknameAvailabilityService nicknameAvailabilityService;

    @MockitoBean
    private UserProfileService userProfileService;

    @Nested
    @DisplayName("GET /api/v1/users/me")
    class GetMe {

        @Test
        @DisplayName("Happy: REGISTERED 사용자 nickname=\"dfd\" 응답에 그대로 노출")
        void happy_registered_nickname_그대로() throws Exception {
            UUID userId = UUID.randomUUID();
            User user = User.newRegistered(userId, "im.hero.mann@gmail.com", "dfd");
            when(userQueryService.findById(userId)).thenReturn(user);

            mockMvc.perform(get("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.email").value("im.hero.mann@gmail.com"))
                .andExpect(jsonPath("$.nickname").value("dfd"))
                .andExpect(jsonPath("$.accountState").value("REGISTERED"))
                .andExpect(jsonPath("$.role").value("USER"));
        }

        @Test
        @DisplayName("Happy: 한글 닉네임 응답에 그대로 노출")
        void happy_한글_nickname_그대로() throws Exception {
            UUID userId = UUID.randomUUID();
            User user = User.newRegistered(userId, "turtle@example.com", "거북이");
            when(userQueryService.findById(userId)).thenReturn(user);

            mockMvc.perform(get("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("거북이"));
        }

        @Test
        @DisplayName("Edge: nickname null (미설정) 응답 nickname=null 그대로")
        void edge_nickname_null_그대로() throws Exception {
            UUID userId = UUID.randomUUID();
            User user = User.newRegistered(userId, "x@example.com", null);
            when(userQueryService.findById(userId)).thenReturn(user);

            mockMvc.perform(get("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").doesNotExist());
        }

        @Test
        @DisplayName("Negative: 사용자 미존재 → 404 ProblemDetail")
        void negative_user_not_found_404() throws Exception {
            UUID userId = UUID.randomUUID();
            when(userQueryService.findById(userId))
                .thenThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

            mockMvc.perform(get("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("Negative: 인증 헤더 없음 → 401")
        void negative_미인증_401() throws Exception {
            mockMvc.perform(get("/api/v1/users/me")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("GET /api/v1/users/nickname/check")
    class CheckNicknameAvailability {

        @Test
        @DisplayName("Happy: 인증 + 사용 가능한 닉네임 → 200 + available=true")
        void happy_인증_가능한닉네임_200_true() throws Exception {
            UUID userId = UUID.randomUUID();
            when(nicknameAvailabilityService.isAvailable(eq(userId), eq("홍길동")))
                .thenReturn(true);

            mockMvc.perform(get("/api/v1/users/nickname/check")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .param("nickname", "홍길동")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
        }

        @Test
        @DisplayName("Happy: 인증 + 형식 위반 또는 중복 닉네임 → 200 + available=false")
        void happy_인증_불가닉네임_200_false() throws Exception {
            UUID userId = UUID.randomUUID();
            when(nicknameAvailabilityService.isAvailable(eq(userId), eq("홍길동")))
                .thenReturn(false);

            mockMvc.perform(get("/api/v1/users/nickname/check")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .param("nickname", "홍길동")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
        }

        @Test
        @DisplayName("Negative: 인증 헤더 없음 → 401")
        void negative_인증없음_401() throws Exception {
            mockMvc.perform(get("/api/v1/users/nickname/check")
                    .param("nickname", "홍길동")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Negative: nickname query parameter 누락 → 400")
        void negative_쿼리파라미터_누락_400() throws Exception {
            UUID userId = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/users/nickname/check")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Edge: 앞뒤 공백 포함 닉네임도 서비스로 그대로 전달된다 (normalize는 서비스 책임)")
        void edge_공백포함닉네임_서비스에전달() throws Exception {
            UUID userId = UUID.randomUUID();
            when(nicknameAvailabilityService.isAvailable(eq(userId), eq("  홍길동  ")))
                .thenReturn(true);

            mockMvc.perform(get("/api/v1/users/nickname/check")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .param("nickname", "  홍길동  ")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/users/me")
    class UpdateMyProfile {

        @Test
        @DisplayName("Happy: 닉네임 변경 요청 → 200 + 변경된 nickname 반환")
        void happy_닉네임변경_200() throws Exception {
            UUID userId = UUID.randomUUID();
            ProfileUpdateResponse mockResponse = new ProfileUpdateResponse(
                userId, "새닉네임", null, OffsetDateTime.now());
            when(userProfileService.updateMyProfile(eq(userId), any()))
                .thenReturn(mockResponse);

            mockMvc.perform(patch("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nickname\":\"새닉네임\",\"profileImageUrl\":null}")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.nickname").value("새닉네임"));
        }

        @Test
        @DisplayName("Happy: profileImageUrl만 변경 → 200 + 변경된 profileImageUrl 반환")
        void happy_프로필이미지변경_200() throws Exception {
            UUID userId = UUID.randomUUID();
            ProfileUpdateResponse mockResponse = new ProfileUpdateResponse(
                userId, "기존닉네임", "https://example.com/img.png", OffsetDateTime.now());
            when(userProfileService.updateMyProfile(eq(userId), any()))
                .thenReturn(mockResponse);

            mockMvc.perform(patch("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nickname\":null,\"profileImageUrl\":\"https://example.com/img.png\"}")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageUrl").value("https://example.com/img.png"))
                .andExpect(jsonPath("$.nickname").value("기존닉네임"));
        }

        @Test
        @DisplayName("Negative: 닉네임 형식 위반 → 400 ProblemDetail")
        void negative_형식위반_400() throws Exception {
            UUID userId = UUID.randomUUID();
            when(userProfileService.updateMyProfile(eq(userId), any()))
                .thenThrow(new BusinessException(UserErrorCode.NICKNAME_INVALID_FORMAT));

            mockMvc.perform(patch("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nickname\":\"invalid!!\",\"profileImageUrl\":null}")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: 닉네임 중복 → 409 ProblemDetail")
        void negative_닉네임중복_409() throws Exception {
            UUID userId = UUID.randomUUID();
            when(userProfileService.updateMyProfile(eq(userId), any()))
                .thenThrow(new BusinessException(UserErrorCode.NICKNAME_DUPLICATED));

            mockMvc.perform(patch("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nickname\":\"중복닉네임\",\"profileImageUrl\":null}")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("Negative: 인증 헤더 없음 → 401")
        void negative_인증없음_401() throws Exception {
            mockMvc.perform(patch("/api/v1/users/me")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nickname\":\"닉네임\",\"profileImageUrl\":null}")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Edge: nickname 50자 초과 → 400 Bean Validation 실패")
        void edge_닉네임50자초과_400() throws Exception {
            UUID userId = UUID.randomUUID();
            String longNickname = "가".repeat(51);

            mockMvc.perform(patch("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"nickname\":\"" + longNickname + "\",\"profileImageUrl\":null}")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/users/me")
    class DeleteMe {

        @Test
        @DisplayName("Happy: REGISTERED 사용자 탈퇴 → 204 No Content")
        void happy_registered_탈퇴_204() throws Exception {
            UUID userId = UUID.randomUUID();
            doNothing().when(userCommandService).withdraw(userId);

            mockMvc.perform(delete("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED"))
                .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Happy: 이미 탈퇴한 사용자 재요청 → 204 No Content (idempotent)")
        void happy_이미탈퇴한사용자_재요청_204() throws Exception {
            UUID userId = UUID.randomUUID();
            doNothing().when(userCommandService).withdraw(userId);

            mockMvc.perform(delete("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED"))
                .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Edge: ADMIN 역할 사용자 탈퇴 → 204 No Content")
        void edge_admin_탈퇴_204() throws Exception {
            UUID userId = UUID.randomUUID();
            doNothing().when(userCommandService).withdraw(userId);

            mockMvc.perform(delete("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "ADMIN")
                    .header("X-Account-State", "REGISTERED"))
                .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Negative: 미인증 요청 → 401")
        void negative_미인증_401() throws Exception {
            mockMvc.perform(delete("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Negative: GUEST 헤더만 존재 (X-User-Id 없음) → 403")
        void negative_guest_403() throws Exception {
            // GUEST 는 UserAuthentication 이 아닌 GuestAuthentication 이 주입되어 hasRole('USER') 실패
            UUID guestId = UUID.randomUUID();
            mockMvc.perform(delete("/api/v1/users/me")
                    .header("X-Guest-Id", guestId.toString()))
                .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Negative: 서비스에서 BusinessException 발생 시 ProblemDetail 반환")
        void negative_서비스예외_problemDetail() throws Exception {
            UUID userId = UUID.randomUUID();
            doThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND))
                .when(userCommandService).withdraw(userId);

            mockMvc.perform(delete("/api/v1/users/me")
                    .header("X-User-Id", userId.toString())
                    .header("X-User-Role", "USER")
                    .header("X-Account-State", "REGISTERED"))
                .andExpect(status().isNotFound());
        }
    }
}
