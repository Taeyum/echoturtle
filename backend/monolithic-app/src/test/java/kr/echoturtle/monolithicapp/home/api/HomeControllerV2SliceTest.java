package kr.echoturtle.monolithicapp.home.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.home.application.HomeActiveService;
import kr.echoturtle.monolithicapp.home.dto.HomeActiveResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = HomeControllerV2.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class, ProblemDetailFactory.class, ClockConfig.class})
class HomeControllerV2SliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HomeActiveService homeActiveService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    private HomeActiveResponse sampleResponse;

    @BeforeEach
    void setUp() {
        this.sampleResponse = new HomeActiveResponse(
                false,
                new HomeActiveResponse.TodayStats(10L, 0L),
                new HomeActiveResponse.CumulativeStats(42L, 8L),
                null,
                List.of(),
                "오늘도 시작해요"
        );
    }

    @Nested
    @DisplayName("GET /api/v1/home/active — 정식 V1 엔드포인트")
    class V1Endpoint {

        @Test
        @DisplayName("200 응답과 composite JSON schema를 반환한다")
        void returnsCompositeSchema() throws Exception {
            given(HomeControllerV2SliceTest.this.homeActiveService.getActiveComposite())
                    .willReturn(sampleResponse);

            HomeControllerV2SliceTest.this.mockMvc.perform(get("/api/v1/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hasActiveRaid").value(false))
                    .andExpect(jsonPath("$.todayStats.totalCollected").value(10))
                    .andExpect(jsonPath("$.todayStats.totalParticipants").value(0))
                    .andExpect(jsonPath("$.cumulativeStats.officialCollectedCount").value(42))
                    .andExpect(jsonPath("$.cumulativeStats.officialParticipantCount").value(8))
                    .andExpect(jsonPath("$.activeRaid").doesNotExist())
                    .andExpect(jsonPath("$.robots").isArray())
                    .andExpect(jsonPath("$.mottoMessage").isString());
        }

        @Test
        @DisplayName("Deprecation 헤더가 응답에 포함되지 않는다")
        void doesNotContainDeprecationHeader() throws Exception {
            given(HomeControllerV2SliceTest.this.homeActiveService.getActiveComposite())
                    .willReturn(sampleResponse);

            HomeControllerV2SliceTest.this.mockMvc.perform(get("/api/v1/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("Deprecation"))
                    .andExpect(header().doesNotExist("Sunset"));
        }
    }

    @Nested
    @DisplayName("GET /api/v2/home/active — deprecated V2 엔드포인트")
    class V2Endpoint {

        @Test
        @DisplayName("200 응답과 composite JSON schema를 반환한다")
        void returnsCompositeSchema() throws Exception {
            given(HomeControllerV2SliceTest.this.homeActiveService.getActiveComposite())
                    .willReturn(sampleResponse);

            HomeControllerV2SliceTest.this.mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hasActiveRaid").value(false))
                    .andExpect(jsonPath("$.todayStats.totalCollected").value(10))
                    .andExpect(jsonPath("$.todayStats.totalParticipants").value(0))
                    .andExpect(jsonPath("$.activeRaid").doesNotExist())
                    .andExpect(jsonPath("$.robots").isArray())
                    .andExpect(jsonPath("$.mottoMessage").isString());
        }

        @Test
        @DisplayName("Deprecation: true 헤더를 포함한다")
        void containsDeprecationHeader() throws Exception {
            given(HomeControllerV2SliceTest.this.homeActiveService.getActiveComposite())
                    .willReturn(sampleResponse);

            HomeControllerV2SliceTest.this.mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Deprecation", "true"));
        }

        @Test
        @DisplayName("Sunset 헤더와 V1 successor Link 헤더를 포함한다")
        void containsSunsetAndLinkHeaders() throws Exception {
            given(HomeControllerV2SliceTest.this.homeActiveService.getActiveComposite())
                    .willReturn(sampleResponse);

            HomeControllerV2SliceTest.this.mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Sunset", "Sun, 31 May 2026 00:00:00 GMT"))
                    .andExpect(header().string("Link", "<http://localhost:8080/api/v1/home/active>; rel=\"successor-version\""));
        }
    }
}
