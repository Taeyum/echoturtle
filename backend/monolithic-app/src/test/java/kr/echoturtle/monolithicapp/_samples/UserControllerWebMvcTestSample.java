package kr.echoturtle.monolithicapp._samples;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * @WebMvcTest 샘플 — UserController 가 작성되면 아래와 같이 슬라이스 테스트한다.
 *
 * <p>설계 근거: docs/05_test-strategy.md §3, §4</p>
 *
 * <ul>
 *   <li>{@code @WebMvcTest(controllers = UserController.class)} 로 슬라이스 한정.</li>
 *   <li>{@code @MockBean} 으로 application 레이어 의존성 주입.</li>
 *   <li>SecurityFilterChain 도 함께 로딩되므로 인증 mock 또는 {@code @WithMockUser} 사용.</li>
 * </ul>
 *
 * @since 2026-04-22
 */
@Disabled("UserController 미생성 상태이므로 샘플로만 보존. 실제 작성 시 @Disabled 제거")
class UserControllerWebMvcTestSample {

    /*
     * 실제 코드 예시 (UserController가 만들어지면 다음과 같이 작성):
     *
     * @WebMvcTest(controllers = UserController.class)
     * @AutoConfigureMockMvc(addFilters = false)  // 또는 @WithMockUser
     * class UserControllerWebMvcTest {
     *
     *     @Autowired private MockMvc mockMvc;
     *     @Autowired private ObjectMapper objectMapper;
     *     @MockBean private UserService userService;
     *
     *     @Test
     *     @DisplayName("GET /api/v1/users/me — REGISTERED 사용자 정보 조회 시 200 OK")
     *     void getMe_whenRegistered_thenReturns200() throws Exception {
     *         // Given
     *         UUID userId = UUID.randomUUID();
     *         given(userService.getMe(userId)).willReturn(
     *             new UserResponse(userId, "REGISTERED", "USER", null, "u@e.com", "닉", null, null, null, Instant.now(), Instant.now())
     *         );
     *
     *         // When
     *         mockMvc.perform(get("/api/v1/users/me")
     *                 .header("Authorization", "Bearer test-token")
     *                 .with(user(userId.toString()).authorities(new SimpleGrantedAuthority("ROLE_USER"))))
     *             // Then
     *             .andDo(print())
     *             .andExpect(status().isOk())
     *             .andExpect(jsonPath("$.accountState").value("REGISTERED"))
     *             .andExpect(jsonPath("$.email").value("u@e.com"));
     *     }
     * }
     */

    @Test
    @DisplayName("샘플 placeholder — 실제 컨트롤러 작성 시 위 주석 코드를 활성화")
    void placeholder() {
        // intentionally empty
    }
}
