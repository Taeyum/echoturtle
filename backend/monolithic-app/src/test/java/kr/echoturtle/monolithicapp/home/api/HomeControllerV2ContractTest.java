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

import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link HomeControllerV2} V1·V2 엔드포인트 contract 고정 테스트.
 *
 * <p>V1({@code /api/v1/home/active}) 200 응답 구조,
 * V2({@code /api/v2/home/active})의 Deprecation·Sunset·Link(RFC 8594/RFC 3986 absolute URI) 헤더를 고정한다.</p>
 *
 * @since 2026-04-26
 */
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
class HomeControllerV2ContractTest {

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
                new HomeActiveResponse.TodayStats(5L, 2L),
                new HomeActiveResponse.CumulativeStats(24L, 6L),
                null,
                List.of(),
                "쓰레기 없는 도시를 만들어요"
        );
    }

    // -----------------------------------------------------------------------
    // V1 canonical — 200 응답 필드 고정
    // -----------------------------------------------------------------------

    /**
     * V1 canonical 경로의 200 응답 필드 구조를 고정한다.
     */
    @Nested
    @DisplayName("GET /api/v1/home/active — V1 canonical 응답 contract")
    class V1CanonicalContract {

        @Test
        @DisplayName("v1 canonical GET은 200 HomeActiveResponse를 반환한다")
        void v1_canonical_GET은_200_HomeActiveResponse() throws Exception {
            // Given
            given(homeActiveService.getActiveComposite()).willReturn(sampleResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hasActiveRaid").isBoolean())
                    .andExpect(jsonPath("$.todayStats").exists())
                    .andExpect(jsonPath("$.cumulativeStats").exists())
                    .andExpect(jsonPath("$.cumulativeStats.officialParticipantCount").value(6))
                    .andExpect(jsonPath("$.robots").isArray())
                    .andExpect(jsonPath("$.mottoMessage").isString());
        }

        @Test
        @DisplayName("V1 canonical 응답에 Deprecation 헤더가 없다")
        void v1_canonical_응답에_Deprecation_헤더_없음() throws Exception {
            // Given
            given(homeActiveService.getActiveComposite()).willReturn(sampleResponse);

            // When & Then
            mockMvc.perform(get("/api/v1/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("Deprecation"))
                    .andExpect(header().doesNotExist("Sunset"))
                    .andExpect(header().doesNotExist("Link"));
        }
    }

    // -----------------------------------------------------------------------
    // V2 deprecated alias — 200 응답 본문 동등성
    // -----------------------------------------------------------------------

    /**
     * V2 deprecated alias 경로가 V1과 동일한 본문을 반환함을 고정한다.
     */
    @Nested
    @DisplayName("GET /api/v2/home/active — V2 deprecated alias 응답 본문 동등성")
    class V2AliasBodyContract {

        @Test
        @DisplayName("v2 alias GET은 200 HomeActiveResponse 동일 본문을 반환한다")
        void v2_alias_GET은_200_HomeActiveResponse_동일_본문() throws Exception {
            // Given
            given(homeActiveService.getActiveComposite()).willReturn(sampleResponse);

            // When & Then
            mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hasActiveRaid").value(false))
                    .andExpect(jsonPath("$.todayStats.totalCollected").value(5))
                    .andExpect(jsonPath("$.todayStats.totalParticipants").value(2))
                    .andExpect(jsonPath("$.mottoMessage").value("쓰레기 없는 도시를 만들어요"));
        }
    }

    // -----------------------------------------------------------------------
    // V2 deprecated alias — RFC 8594 / RFC 3986 헤더 고정
    // -----------------------------------------------------------------------

    /**
     * V2 응답의 Deprecation·Sunset·Link 헤더를 RFC 8594 / RFC 3986 기준으로 고정한다.
     */
    @Nested
    @DisplayName("GET /api/v2/home/active — deprecated 헤더 contract (RFC 8594 / RFC 3986)")
    class V2DeprecationHeaderContract {

        @Test
        @DisplayName("v2 alias 응답은 Deprecation: true 헤더를 포함한다")
        void v2_alias_응답은_Deprecation_true_헤더() throws Exception {
            // Given
            given(homeActiveService.getActiveComposite()).willReturn(sampleResponse);

            // When & Then
            mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Deprecation", "true"));
        }

        @Test
        @DisplayName("v2 alias 응답은 Sunset 2026-05-31 헤더를 포함한다")
        void v2_alias_응답은_Sunset_2026_05_31_헤더() throws Exception {
            // Given
            given(homeActiveService.getActiveComposite()).willReturn(sampleResponse);

            // When & Then
            mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Sunset", "Sun, 31 May 2026 00:00:00 GMT"));
        }

        @Test
        @DisplayName("v2 alias 응답 Link 헤더는 RFC 3986 absolute URI 패턴이다")
        void v2_alias_응답_Link_헤더는_RFC3986_absolute_URI() throws Exception {
            // Given
            given(homeActiveService.getActiveComposite()).willReturn(sampleResponse);

            // When & Then — <http://...> 또는 <https://...> 패턴 + rel="successor-version"
            mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Link",
                            matchesPattern("<https?://[^>]+/api/v1/home/active>; rel=\"successor-version\"")));
        }

        @Test
        @DisplayName("v2 alias 응답 Link 헤더는 /api/v1/home/active successor path를 포함한다")
        void v2_alias_응답_Link_헤더에_v1_path_포함() throws Exception {
            // Given
            given(homeActiveService.getActiveComposite()).willReturn(sampleResponse);

            // When & Then
            mockMvc.perform(get("/api/v2/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Link",
                            matchesPattern(".*api/v1/home/active.*")));
        }
    }
}
