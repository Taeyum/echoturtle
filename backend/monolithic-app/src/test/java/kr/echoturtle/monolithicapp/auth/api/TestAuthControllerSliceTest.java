package kr.echoturtle.monolithicapp.auth.api;

import kr.echoturtle.monolithicapp.auth.application.TestJwtIssueUseCase;
import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenCommand;
import kr.echoturtle.monolithicapp.auth.application.dto.TestAuthTokenResult;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.TestAuthSecurityConfig;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link TestAuthController} Web 레이어 Slice 테스트.
 *
 * @since 2026-05-04
 */
@WebMvcTest(
        controllers = TestAuthController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@ActiveProfiles({"dev", "test-auth"})
@TestPropertySource(properties = {
        "app.test.auth.enabled=true",
        "app.test.auth.key=secret"
})
@Import({ProblemDetailFactory.class, ClockConfig.class, TestAuthSecurityConfig.class})
@DisplayName("테스트 인증 컨트롤러")
class TestAuthControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TestJwtIssueUseCase testJwtIssueUseCase;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Test
    @DisplayName("POST /test/auth/token 요청을 유스케이스에 위임하고 Bearer 응답을 반환한다")
    void issueToken() throws Exception {
        final UUID userId = UUID.fromString("11111111-1111-4111-8111-111111111111");
        when(testJwtIssueUseCase.issue(
                eq("secret"),
                eq(new TestAuthTokenCommand(userId, "USER", "REGISTERED", null))
        )).thenReturn(new TestAuthTokenResult("access-token", 3600));

        mockMvc.perform(post("/test/auth/token")
                        .header("X-Test-Auth-Key", "secret")
                        .contentType("application/json")
                        .content("""
                                {
                                  "userId": "11111111-1111-4111-8111-111111111111",
                                  "role": "USER",
                                  "accountState": "REGISTERED"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600));
    }
}
