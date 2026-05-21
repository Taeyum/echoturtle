package kr.echoturtle.user.api;

import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.user.application.GuestContextResolverService;
import kr.echoturtle.user.application.GuestContextResolverService.GuestContext;
import kr.echoturtle.user.application.PromoteResult;
import kr.echoturtle.user.application.UserCommandService;
import kr.echoturtle.user.application.UserErrorCode;
import kr.echoturtle.user.config.SecurityConfig;
import kr.echoturtle.user.domain.OAuthProvider;
import kr.echoturtle.user.domain.User;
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
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GuestUserController 슬라이스 테스트.
 *
 * <p>Gateway contract endpoint 및 Auth contract promote endpoint를 검증한다.
 * X-Turtle-Internal-Service 헤더 기반 ROLE_INTERNAL_SERVICE 인증 검증을 포함한다.</p>
 *
 * @since 2026-05-10
 */
@WebMvcTest(GuestUserController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class, GlobalExceptionHandler.class})
@MockitoBean(types = JpaMetamodelMappingContext.class)
@DisplayName("GuestUserController 슬라이스 테스트")
class GuestUserControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserCommandService userCommandService;

    @MockitoBean
    private GuestContextResolverService guestContextResolverService;

    @Nested
    @DisplayName("GET /internal/users/guest/by-guest-id/{guestId}")
    class FindByGuestId {

        @Test
        @DisplayName("Happy: X-Turtle-Internal-Service 헤더 + 존재하는 guestId → 200 + {id}")
        void happy_헤더있음_존재하는_guestId_200() throws Exception {
            UUID guestId = UUID.randomUUID();
            GuestContext ctx = new GuestContext(guestId, "GUEST", "USER");
            when(guestContextResolverService.resolveByGuestId(guestId)).thenReturn(Optional.of(ctx));

            mockMvc.perform(get("/internal/users/guest/by-guest-id/{guestId}", guestId)
                    .header("X-Turtle-Internal-Service", "gateway-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(guestId.toString()));
        }

        @Test
        @DisplayName("Negative: X-Turtle-Internal-Service 헤더 없음 → 401 (인증 없음)")
        void negative_헤더없음_401() throws Exception {
            UUID guestId = UUID.randomUUID();

            mockMvc.perform(get("/internal/users/guest/by-guest-id/{guestId}", guestId)
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Edge: X-Turtle-Internal-Service 헤더 있으나 존재하지 않는 guestId → 404")
        void edge_헤더있음_없는_guestId_404() throws Exception {
            UUID guestId = UUID.randomUUID();
            when(guestContextResolverService.resolveByGuestId(guestId)).thenReturn(Optional.empty());

            mockMvc.perform(get("/internal/users/guest/by-guest-id/{guestId}", guestId)
                    .header("X-Turtle-Internal-Service", "gateway-service")
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("POST /internal/users/promote — Auth contract 정합 검증")
    class Promote {

        @Test
        @DisplayName("Happy: Auth contract shape (guestId/externalId) → 200 + {userId, role, accountState, wasNewlyCreated=false}")
        void happy_Auth_contract_shape_200() throws Exception {
            UUID guestId = UUID.randomUUID();
            User promoted = User.newGuest(guestId, guestId);
            promoted.promote("test@example.com", "테스트유저");

            when(userCommandService.promoteOrCreate(
                    eq(guestId),
                    eq(OAuthProvider.KAKAO),
                    eq("kakao-12345"),
                    eq("test@example.com"),
                    eq("테스트유저")))
                .thenReturn(new PromoteResult(promoted, false));

            String requestBody = """
                {
                  "guestId": "%s",
                  "provider": "KAKAO",
                  "externalId": "kakao-12345",
                  "email": "test@example.com",
                  "nickname": "테스트유저"
                }
                """.formatted(guestId);

            mockMvc.perform(post("/internal/users/promote")
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(guestId.toString()))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.accountState").value("REGISTERED"))
                .andExpect(jsonPath("$.email").value("test@example.com"))
                .andExpect(jsonPath("$.nickname").value("테스트유저"))
                .andExpect(jsonPath("$.lastActiveAt").exists())
                .andExpect(jsonPath("$.wasNewlyCreated").value(false));
        }

        @Test
        @DisplayName("Happy: guestId 없는 payload(신규 OAuth login) → 200 + wasNewlyCreated=true")
        void happy_nullGuestId_200() throws Exception {
            UUID newUserId = UUID.randomUUID();
            User newUser = User.newGuest(newUserId, newUserId);
            newUser.promote("new@example.com", "신규유저");

            when(userCommandService.promoteOrCreate(
                    isNull(),
                    eq(OAuthProvider.GOOGLE),
                    eq("google-new-sub"),
                    eq("new@example.com"),
                    eq("신규유저")))
                .thenReturn(new PromoteResult(newUser, true));

            String requestBody = """
                {
                  "provider": "GOOGLE",
                  "externalId": "google-new-sub",
                  "email": "new@example.com",
                  "nickname": "신규유저"
                }
                """;

            mockMvc.perform(post("/internal/users/promote")
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(newUserId.toString()))
                .andExpect(jsonPath("$.accountState").value("REGISTERED"))
                .andExpect(jsonPath("$.wasNewlyCreated").value(true));
        }

        @Test
        @DisplayName("Happy: 동일 (provider, externalId) 재호출 시 기존 userId를 반환하고 wasNewlyCreated=false이다 (idempotent)")
        void happy_existingLink_returnsExistingUserId() throws Exception {
            UUID existingUserId = UUID.randomUUID();
            User existingUser = User.newGuest(existingUserId, existingUserId);
            existingUser.promote("existing@example.com", "기존유저");

            when(userCommandService.promoteOrCreate(
                    any(),
                    eq(OAuthProvider.GOOGLE),
                    eq("google-existing-sub"),
                    any(),
                    any()))
                .thenReturn(new PromoteResult(existingUser, false));

            String requestBody = """
                {
                  "provider": "GOOGLE",
                  "externalId": "google-existing-sub",
                  "nickname": "새닉네임무시"
                }
                """;

            mockMvc.perform(post("/internal/users/promote")
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(existingUserId.toString()))
                .andExpect(jsonPath("$.wasNewlyCreated").value(false));
        }

        @Test
        @DisplayName("Negative: 구 contract shape (userId/providerSub — externalId 필드 누락) → 400")
        void negative_legacy_userId_field_400() throws Exception {
            // externalId(@NotBlank) 없이 구 field명(providerSub)만 있으면 검증 실패
            String legacyRequestBody = """
                {
                  "userId": "%s",
                  "provider": "KAKAO",
                  "providerSub": "kakao-12345"
                }
                """.formatted(UUID.randomUUID());

            mockMvc.perform(post("/internal/users/promote")
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(legacyRequestBody))
                .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: email 없는 신규 OAuth 진입 → 400 (EMAIL_REQUIRED, USER_006)")
        void negative_missingEmail_newRegistered_400() throws Exception {
            when(userCommandService.promoteOrCreate(
                    isNull(),
                    eq(OAuthProvider.GOOGLE),
                    eq("google-no-email"),
                    isNull(),
                    eq("닉네임")))
                .thenThrow(new BusinessException(UserErrorCode.EMAIL_REQUIRED));

            String requestBody = """
                {
                  "provider": "GOOGLE",
                  "externalId": "google-no-email",
                  "nickname": "닉네임"
                }
                """;

            mockMvc.perform(post("/internal/users/promote")
                    .header("X-Turtle-Internal-Service", "auth-service")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("USER_006"));
        }

        @Test
        @DisplayName("Negative: X-Turtle-Internal-Service 헤더 없음 → 401")
        void negative_noHeader_401() throws Exception {
            String requestBody = """
                {
                  "provider": "GOOGLE",
                  "externalId": "google-sub-xyz"
                }
                """;

            mockMvc.perform(post("/internal/users/promote")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody))
                .andExpect(status().isUnauthorized());
        }
    }
}
