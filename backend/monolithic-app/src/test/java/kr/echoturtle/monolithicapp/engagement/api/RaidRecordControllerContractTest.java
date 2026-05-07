package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRecordDetailResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link RaidRecordController} 응답 contract 고정 테스트.
 *
 * @since 2026-05-07
 */
@WebMvcTest(
        controllers = RaidRecordController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class RaidRecordControllerContractTest {

    private static final String RAID_ID = "33333333-3333-3333-3333-333333333333";
    private static final UUID RAID_UUID = UUID.fromString(RAID_ID);
    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RaidLifecycleService raidLifecycleService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Test
    @DisplayName("GET 시민 기록 상세 응답에 expired 필드가 노출된다")
    void GET_citizen_record_detail_응답에_expired_필드가_노출된다() throws Exception {
        given(this.raidLifecycleService.findCompletedById(RAID_UUID, RaidType.CITIZEN))
                .willReturn(stubCitizenRecordDetail());

        this.mockMvc.perform(get("/api/v1/raid-records/citizen/{raidId}", RAID_ID)
                        .with(authentication(userAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.raidId").value(RAID_ID))
                .andExpect(jsonPath("$.type").value("CITIZEN"))
                .andExpect(jsonPath("$.expired").isBoolean())
                .andExpect(jsonPath("$.expired").value(false));
    }

    private static CitizenRecordDetailResponse stubCitizenRecordDetail() {
        return new CitizenRecordDetailResponse(
                RAID_UUID,
                RaidType.CITIZEN,
                RaidStatus.COMPLETED,
                "시민 레이드 제목",
                "시민 레이드 설명",
                "광장",
                37.6,
                127.1,
                2,
                OffsetDateTime.parse("2026-05-01T09:00:00Z"),
                OffsetDateTime.parse("2026-05-01T12:00:00Z"),
                UUID.fromString("10000000-0000-0000-0000-000000000002"),
                "닉네임샘플",
                false,
                List.of()
        );
    }

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }
}
