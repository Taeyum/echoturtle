package kr.echoturtle.monolithicapp.robotcollection.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.robotcollection.application.HeatmapService;
import kr.echoturtle.monolithicapp.robotcollection.dto.HeatmapDetailResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link HeatmapController} Web 레이어 Slice 테스트 뼈대.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * 컨트롤러 의존 Bean을 {@link MockitoBean}으로 제공하여
 * Web 레이어 슬라이스 컨텍스트 로딩을 검증한다.</p>
 *
 * <p>각 엔드포인트 별 assertion은 후속 작업에서 추가한다.</p>
 *
 * @since 2026-04-25
 */
@WebMvcTest(
        controllers = HeatmapController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class HeatmapControllerSliceTest {

    private static final UUID RAID_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final LocalDate QUERY_DATE = LocalDate.parse("2026-05-06");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HeatmapService heatmapService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Test
    @DisplayName("Slice context 로딩 검증 — 후속 작업에서 엔드포인트 assertion 추가")
    void sliceLoads() {
        // 후속 작업에서 실제 endpoint 별 assertion 추가
    }

    @Test
    @DisplayName("bbox query parameter는 service 조회 조건에 전달하지 않는다")
    void bbox_query_parameter는_service_조회_조건에_전달하지_않는다() throws Exception {
        given(this.heatmapService.detail(eq(RAID_ID), eq(QUERY_DATE), eq("PLASTIC")))
                .willReturn(stubHeatmapDetail());

        this.mockMvc.perform(get("/api/v1/heatmaps/{raidId}", RAID_ID)
                        .param("bbox", "126.0,37.0,127.0,38.0")
                        .param("date", QUERY_DATE.toString())
                        .param("trashType", "PLASTIC")
                        .with(authentication(userAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.raidId").value(RAID_ID.toString()))
                .andExpect(jsonPath("$.date").value(QUERY_DATE.toString()));

        then(this.heatmapService).should().detail(RAID_ID, QUERY_DATE, "PLASTIC");
    }

    private static HeatmapDetailResponse stubHeatmapDetail() {
        return new HeatmapDetailResponse(
                RAID_ID,
                "히트맵 대상 레이드",
                QUERY_DATE,
                new HeatmapDetailResponse.Stats(0L, 0L, 0, 0L),
                List.of(),
                List.of()
        );
    }

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }
}
