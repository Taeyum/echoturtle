package kr.echoturtle.robotdevice.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.robotdevice.application.IssueManualControlService;
import kr.echoturtle.robotdevice.application.port.in.IssueManualControlUseCase;
import kr.echoturtle.robotdevice.config.SecurityConfig;
import kr.echoturtle.robotdevice.domain.RobotDeviceErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link IotManualControlController} 슬라이스 테스트.
 *
 * <p>Bean Validation, 권한 검증, 서비스 위임 경로를 검증한다.</p>
 *
 * @since 2026-05-19
 */
@WebMvcTest(controllers = IotManualControlController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class})
@DisplayName("IotManualControlController 슬라이스 테스트")
class IotManualControlControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IssueManualControlService manualControlService;

    // ─── Happy ──────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 요청")
    class Happy {

        @Test
        @WithMockUser(roles = "ADMIN")
        @DisplayName("ADMIN 권한으로 유효한 수동 제어 요청 시 202 Accepted 를 반환한다")
        void adminRole_validRequest_returns202() throws Exception {
            // Given
            when(manualControlService.issue(any()))
                    .thenReturn(new IssueManualControlUseCase.IssueManualControlResult(
                            "cmd-001", "ACCEPTED"));
            final String body = """
                    {"linear_x": 0.5, "angular_z": -0.3}
                    """;

            // When & Then
            mockMvc.perform(post("/api/v1/iot/robots/TURTLE-001/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.commandId").value("cmd-001"))
                    .andExpect(jsonPath("$.status").value("ACCEPTED"))
                    .andExpect(jsonPath("$.command").value("MANUAL_CONTROL"));
        }

        @Test
        @WithMockUser(roles = "SUPER_ADMIN")
        @DisplayName("SUPER_ADMIN 권한으로 요청 시 202 Accepted 를 반환한다")
        void superAdminRole_validRequest_returns202() throws Exception {
            // Given
            when(manualControlService.issue(any()))
                    .thenReturn(new IssueManualControlUseCase.IssueManualControlResult(
                            "cmd-002", "ACCEPTED"));
            final String body = """
                    {"linear_x": 0.0, "angular_z": 0.0}
                    """;

            // When & Then
            mockMvc.perform(post("/api/v1/iot/robots/TURTLE-002/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.robotId").value("TURTLE-002"));
        }
    }

    // ─── Edge ───────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 처리")
    class Edge {

        @Test
        @WithMockUser(roles = "ADMIN")
        @DisplayName("linear_x=1.0 최대 경계값으로 요청 시 202 Accepted 를 반환한다")
        void maxBoundary_linearX_returns202() throws Exception {
            // Given
            when(manualControlService.issue(any()))
                    .thenReturn(new IssueManualControlUseCase.IssueManualControlResult(
                            "cmd-003", "ACCEPTED"));
            final String body = """
                    {"linear_x": 1.0, "angular_z": -1.0}
                    """;

            // When & Then
            mockMvc.perform(post("/api/v1/iot/robots/TURTLE-001/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isAccepted());
        }

        @Test
        @WithMockUser(roles = "ADMIN")
        @DisplayName("angular_z=-1.0 최솟값 경계로 요청 시 202 Accepted 를 반환한다")
        void minBoundary_angularZ_returns202() throws Exception {
            // Given
            when(manualControlService.issue(any()))
                    .thenReturn(new IssueManualControlUseCase.IssueManualControlResult(
                            "cmd-004", "ACCEPTED"));
            final String body = """
                    {"linear_x": -1.0, "angular_z": -1.0}
                    """;

            // When & Then
            mockMvc.perform(post("/api/v1/iot/robots/TURTLE-001/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isAccepted());
        }
    }

    // ─── Negative ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 케이스")
    class Negative {

        @Test
        @DisplayName("Anonymous 접근 시 401 또는 403 을 반환한다")
        void anonymous_returns401or403() throws Exception {
            final String body = """
                    {"linear_x": 0.5, "angular_z": 0.5}
                    """;

            mockMvc.perform(post("/api/v1/iot/robots/TURTLE-001/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @WithMockUser(roles = "ADMIN")
        @DisplayName("linear_x 누락 시 400 Bad Request 를 반환한다")
        void missingLinearX_returns400() throws Exception {
            final String body = """
                    {"angular_z": 0.5}
                    """;

            mockMvc.perform(post("/api/v1/iot/robots/TURTLE-001/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @WithMockUser(roles = "ADMIN")
        @DisplayName("linear_x 가 1.0 초과 시 400 Bad Request 를 반환한다")
        void linearXExceedsMax_returns400() throws Exception {
            final String body = """
                    {"linear_x": 1.1, "angular_z": 0.5}
                    """;

            mockMvc.perform(post("/api/v1/iot/robots/TURTLE-001/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @WithMockUser(roles = "ADMIN")
        @DisplayName("로봇을 찾을 수 없으면 404 Not Found 를 반환한다")
        void deviceNotFound_returns404() throws Exception {
            // Given
            when(manualControlService.issue(any()))
                    .thenThrow(new BusinessException(RobotDeviceErrorCode.DEVICE_NOT_FOUND));
            final String body = """
                    {"linear_x": 0.5, "angular_z": 0.5}
                    """;

            // When & Then
            mockMvc.perform(post("/api/v1/iot/robots/UNKNOWN/manual-control")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound());
        }
    }
}
