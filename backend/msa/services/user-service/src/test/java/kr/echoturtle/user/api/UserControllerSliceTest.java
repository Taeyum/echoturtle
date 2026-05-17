package kr.echoturtle.user.api;

import java.util.UUID;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.user.application.NicknameAvailabilityService;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserController} 슬라이스 테스트.
 *
 * <p>닉네임 사용 가능 여부 확인 endpoint의 Happy/Edge/Negative 케이스를 검증한다.
 * X-User-Id 헤더 기반 Gateway 인증을 시뮬레이션한다.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class, GlobalExceptionHandler.class})
@MockBean(JpaMetamodelMappingContext.class)
@DisplayName("UserController 슬라이스 테스트")
class UserControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserQueryService userQueryService;

    @MockBean
    private UserCommandService userCommandService;

    @MockBean
    private NicknameAvailabilityService nicknameAvailabilityService;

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
}
