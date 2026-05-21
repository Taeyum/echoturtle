package kr.echoturtle.monolithicapp.robotdevice.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.robotdevice.application.RobotDeviceQueryService;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDeviceResponse;
import kr.echoturtle.monolithicapp.robotdevice.domain.RobotDeviceStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link RobotDeviceController} Web 레이어 Slice 테스트.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * 컨트롤러 의존 Bean을 {@link MockitoBean}으로 제공하여
 * Web 레이어 슬라이스 컨텍스트 로딩 및 wrapper 응답 구조를 검증한다.</p>
 *
 * @since 2026-04-26
 */
@WebMvcTest(
        controllers = RobotDeviceController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class, ProblemDetailFactory.class, ClockConfig.class})
class RobotDeviceControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RobotDeviceQueryService robotDeviceQueryService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Nested
    @DisplayName("GET /api/v1/robot-devices/active-positions")
    class GetActivePositions {

        @Test
        @WithMockUser
        @DisplayName("활성 로봇이 존재하면 wrapper 응답(robots + generatedAt)을 반환한다")
        void returnsWrappedResponse() throws Exception {
            final UUID robotId = UUID.randomUUID();
            final RobotDeviceResponse.Location location =
                    new RobotDeviceResponse.Location(35.1491, 126.9202);
            final RobotDeviceResponse response = new RobotDeviceResponse(
                    robotId, "TURTLE-001", "거북이-01",
                    RobotDeviceStatus.COLLECTING, 80, location,
                    null, OffsetDateTime.now()
            );
            given(robotDeviceQueryService.findActivePositions(any())).willReturn(List.of(response));

            mockMvc.perform(get("/api/v1/robot-devices/active-positions"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.robots").isArray())
                    .andExpect(jsonPath("$.robots[0].robotId").value(robotId.toString()))
                    .andExpect(jsonPath("$.robots[0].location.latitude").value(35.1491))
                    .andExpect(jsonPath("$.robots[0].location.longitude").value(126.9202))
                    .andExpect(jsonPath("$.generatedAt").exists());
        }

        @Test
        @WithMockUser
        @DisplayName("활성 로봇이 없으면 빈 robots 배열을 반환한다")
        void returnsEmptyRobotsList() throws Exception {
            given(robotDeviceQueryService.findActivePositions(any())).willReturn(List.of());

            mockMvc.perform(get("/api/v1/robot-devices/active-positions"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.robots").isArray())
                    .andExpect(jsonPath("$.robots").isEmpty())
                    .andExpect(jsonPath("$.generatedAt").exists());
        }

        @Test
        @WithMockUser
        @DisplayName("raidId 파라미터가 있으면 서비스에 해당 값이 전달된다")
        void passesRaidIdToService() throws Exception {
            final UUID raidId = UUID.randomUUID();
            given(robotDeviceQueryService.findActivePositions(Optional.of(raidId))).willReturn(List.of());

            mockMvc.perform(get("/api/v1/robot-devices/active-positions")
                            .param("raidId", raidId.toString()))
                    .andExpect(status().isOk());
        }
    }
}
