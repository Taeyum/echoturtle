package kr.echoturtle.user.api.internal;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.user.application.UserClaimService;
import kr.echoturtle.user.application.UserClaimService.ClaimResult;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserInternalController} 슬라이스 테스트.
 *
 * <p>GET /internal/users/{userId}/snapshot 및 POST /internal/users/{userId}/claim-guest 의
 * Happy/Edge/Negative 케이스를 검증한다.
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

    @MockitoBean
    private UserClaimService userClaimService;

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

    @Nested
    @DisplayName("POST /internal/users/{userId}/claim-guest")
    class ClaimGuest {

        private static final UUID USER_ID = UUID.randomUUID();
        private static final UUID GUEST_ID = UUID.randomUUID();

        @Test
        @DisplayName("Happy: 정상 흡수 요청 → 200 + userId/claimedGuestId/invalidateGuestSession 반환")
        void happy_정상_흡수_200() throws Exception {
            when(userClaimService.claim(eq(USER_ID), eq(GUEST_ID)))
                    .thenReturn(new ClaimResult(USER_ID, GUEST_ID, true));

            mockMvc.perform(post("/internal/users/{userId}/claim-guest", USER_ID)
                            .header("X-Turtle-Internal-Service", "auth-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"guestId\":\"" + GUEST_ID + "\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value(USER_ID.toString()))
                    .andExpect(jsonPath("$.claimedGuestId").value(GUEST_ID.toString()))
                    .andExpect(jsonPath("$.invalidateGuestSession").value(true));
        }

        @Test
        @DisplayName("Happy: idempotent 재호출 → 200 + invalidateGuestSession=true 동일 응답")
        void happy_idempotent_재호출_200() throws Exception {
            when(userClaimService.claim(eq(USER_ID), eq(GUEST_ID)))
                    .thenReturn(new ClaimResult(USER_ID, GUEST_ID, true));

            mockMvc.perform(post("/internal/users/{userId}/claim-guest", USER_ID)
                            .header("X-Turtle-Internal-Service", "auth-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"guestId\":\"" + GUEST_ID + "\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.invalidateGuestSession").value(true));
        }

        @Test
        @DisplayName("Edge: guestId 가 null 인 요청 본문 → 400 (Validation 실패)")
        void edge_guestId_null_400() throws Exception {
            mockMvc.perform(post("/internal/users/{userId}/claim-guest", USER_ID)
                            .header("X-Turtle-Internal-Service", "auth-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"guestId\":null}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: X-Turtle-Internal-Service 헤더 없음 → 401")
        void negative_헤더없음_401() throws Exception {
            mockMvc.perform(post("/internal/users/{userId}/claim-guest", USER_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"guestId\":\"" + GUEST_ID + "\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Negative: 존재하지 않는 userId → 404 (USER_001)")
        void negative_없는_userId_404() throws Exception {
            when(userClaimService.claim(eq(USER_ID), any()))
                    .thenThrow(new BusinessException(UserErrorCode.USER_NOT_FOUND));

            mockMvc.perform(post("/internal/users/{userId}/claim-guest", USER_ID)
                            .header("X-Turtle-Internal-Service", "auth-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"guestId\":\"" + GUEST_ID + "\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("USER_001"));
        }

        @Test
        @DisplayName("Negative: GUEST 상태 사용자가 claim 시도 → 500 (GlobalExceptionHandler catch-all, ISE 미매핑)")
        void negative_guest_state_500() throws Exception {
            // UserClaimService.claim 이 IllegalStateException 을 던지면
            // GlobalExceptionHandler 의 catch-all Exception → 500 으로 처리된다.
            // (IllegalStateException → 400 매핑은 user-service 전용 ExceptionHandler 추가 시 변경 가능)
            when(userClaimService.claim(eq(USER_ID), any()))
                    .thenThrow(new IllegalStateException("REGISTERED 상태의 사용자만 게스트 자격을 흡수할 수 있습니다"));

            mockMvc.perform(post("/internal/users/{userId}/claim-guest", USER_ID)
                            .header("X-Turtle-Internal-Service", "auth-service")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"guestId\":\"" + GUEST_ID + "\"}")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isInternalServerError());
        }
    }
}
