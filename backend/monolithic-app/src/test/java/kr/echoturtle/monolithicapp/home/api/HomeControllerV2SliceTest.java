package kr.echoturtle.monolithicapp.home.api;

import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.home.application.HomeActiveService;
import kr.echoturtle.monolithicapp.home.dto.HomeActiveResponse;
import org.junit.jupiter.api.DisplayName;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = HomeControllerV2.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class}
                )
        }
)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class HomeControllerV2SliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HomeActiveService homeActiveService;

    @Test
    @DisplayName("GET /api/v2/home/active는 composite JSON schema를 반환한다")
    void getHomeActive_returnsCompositeSchema() throws Exception {
        given(this.homeActiveService.getActiveComposite()).willReturn(new HomeActiveResponse(
                false,
                new HomeActiveResponse.TodayStats(10L, 0L),
                null,
                List.of(),
                "오늘도 시작해요"
        ));

        this.mockMvc.perform(get("/api/v2/home/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasActiveRaid").value(false))
                .andExpect(jsonPath("$.todayStats.totalCollected").value(10))
                .andExpect(jsonPath("$.todayStats.totalParticipants").value(0))
                .andExpect(jsonPath("$.activeRaid").doesNotExist())
                .andExpect(jsonPath("$.robots").isArray())
                .andExpect(jsonPath("$.mottoMessage").isString());
    }
}
