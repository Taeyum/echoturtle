package kr.echoturtle.user.api.internal;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.user.application.UserErrorCode;
import kr.echoturtle.user.application.UserInternalBatchSummaryService;
import kr.echoturtle.user.application.UserQueryService;
import kr.echoturtle.user.application.UserSnapshot;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserInternalController} 슬라이스 테스트.
 *
 * <p>GET /internal/users/{userId}/snapshot 의 Happy/Edge/Negative 케이스를 검증한다.
 * X-Turtle-Internal-Service 헤더 기반 ROLE_INTERNAL_SERVICE 인증 검증을 포함한다.</p>
 *
 * @since 2026-05-16
 */
@WebMvcTest(UserInternalController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class, GlobalExceptionHandler.class})
@MockitoBean(types = JpaMetamodelMappingContext.class)
@DisplayName("UserInternalController 슬라이스 테스트")
class UserInternalControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserQueryService userQueryService;

    @MockitoBean
    private UserInternalBatchSummaryService userInternalBatchSummaryService;

    @Nested
    @DisplayName("GET /internal/users/{userId}/snapshot")
    class GetSnapshot {

        @Test
        @DisplayName("Happy: X-Turtle-Internal-Service 헤더 + 존재하는 userId → 200 + {userId, role, accountState, anonymizedAt=null}")
        void happy_헤더있음_존재하는_userId_200() throws Exception {
            UUID userId = UUID.randomUUID();
            UserSnapshot snapshot = new UserSnapshot(userId, "USER", "REGISTERED", null);
            when(userQueryService.getSnapshot(eq(userId))).thenReturn(snapshot);

            mockMvc.perform(get("/internal/users/{userId}/snapshot", userId)
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.accountState").value("REGISTERED"))
                .andExpect(jsonPath("$.anonymizedAt").isEmpty());
        }

        @Test
        @DisplayName("Happy: ADMIN role 사용자의 스냅샷을 정상 반환한다")
        void happy_adminRole_200() throws Exception {
            UUID userId = UUID.randomUUID();
            UserSnapshot snapshot = new UserSnapshot(userId, "ADMIN", "REGISTERED", null);
            when(userQueryService.getSnapshot(eq(userId))).thenReturn(snapshot);

            mockMvc.perform(get("/internal/users/{userId}/snapshot", userId)
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.accountState").value("REGISTERED"));
        }

        @Test
        @DisplayName("Edge: anonymizedAt 이 설정된 스냅샷 → 서비스가 USER_NOT_FOUND 를 던지면 404")
        void edge_anonymizedAccount_404() throws Exception {
            UUID userId = UUID.randomUUID();
            when(userQueryService.getSnapshot(eq(userId)))
                .thenThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

            mockMvc.perform(get("/internal/users/{userId}/snapshot", userId)
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_001"));
        }

        @Test
        @DisplayName("Edge: GUEST 상태 사용자의 스냅샷은 role=null 로 반환된다")
        void edge_guestUser_roleIsNull() throws Exception {
            UUID userId = UUID.randomUUID();
            UserSnapshot snapshot = new UserSnapshot(userId, null, "GUEST", null);
            when(userQueryService.getSnapshot(eq(userId))).thenReturn(snapshot);

            mockMvc.perform(get("/internal/users/{userId}/snapshot", userId)
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountState").value("GUEST"))
                .andExpect(jsonPath("$.role").isEmpty());
        }

        @Test
        @DisplayName("Negative: X-Turtle-Internal-Service 헤더 없음 → 401 (인증 없음)")
        void negative_헤더없음_401() throws Exception {
            UUID userId = UUID.randomUUID();

            mockMvc.perform(get("/internal/users/{userId}/snapshot", userId)
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 userId → 404 (USER_001)")
        void negative_없는_userId_404() throws Exception {
            UUID userId = UUID.randomUUID();
            when(userQueryService.getSnapshot(eq(userId)))
                .thenThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

            mockMvc.perform(get("/internal/users/{userId}/snapshot", userId)
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_001"));
        }

        @Test
        @DisplayName("Negative: 잘못된 UUID 형식 userId → 400")
        void negative_잘못된_uuid_400() throws Exception {
            mockMvc.perform(get("/internal/users/{userId}/snapshot", "not-a-uuid")
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }
    }
}
