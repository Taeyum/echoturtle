package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.application.RaidRecordQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.CitizenRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.CollectionByType;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.Heatmap;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.Location;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.Summary;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.UncollectedMetric;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse.UncollectedStatus;
import kr.echoturtle.monolithicapp.engagement.dto.RecordTrashPhotoCursorResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RecordTrashPhotoCursorResponse.TrashPhotoItem;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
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
    private RaidRecordQueryService raidRecordQueryService;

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

    @Test
    @DisplayName("GET 공식 기록 상세 응답에 9종 reporting enum 과 density 미포함 heatmap 이 노출된다")
    void GET_official_record_detail_응답에_9종_reporting_enum_과_density_미포함_heatmap_이_노출된다() throws Exception {
        given(this.raidRecordQueryService.findOfficialDetail(RAID_UUID))
                .willReturn(stubOfficialRecordDetail());

        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", RAID_ID)
                        .with(authentication(userAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.raidId").value(RAID_ID))
                .andExpect(jsonPath("$.type").value("OFFICIAL"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.summary.uncollected.status").value("NOT_AVAILABLE"))
                .andExpect(jsonPath("$.summary.uncollected.count").doesNotExist())
                .andExpect(jsonPath("$.heatmap.tiles[0].count").value(3))
                .andExpect(jsonPath("$.heatmap.tiles[0].density").doesNotExist())
                .andExpect(jsonPath("$.collectionByType[0].type").value("CIGARETTE"))
                .andExpect(jsonPath("$.collectionByType[0].photoCount").value(3))
                .andExpect(jsonPath("$.collectionByType[0].photosEndpoint")
                        .value("/api/v1/raid-records/official/" + RAID_ID + "/trash-photos?trashType=CIGARETTE"));
    }

    @Test
    @DisplayName("GET 공식 기록 상세에서 raid 미존재 시 ENG_001 ProblemDetail 을 반환한다")
    void GET_official_record_detail_에서_raid_미존재_시_ENG_001_ProblemDetail_을_반환한다() throws Exception {
        given(this.raidRecordQueryService.findOfficialDetail(RAID_UUID))
                .willThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", RAID_ID)
                        .with(authentication(userAuth())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENG_001"));
    }

    @Test
    @DisplayName("GET 종류별 사진 endpoint 는 cursor pagination 응답을 200 으로 반환한다")
    void GET_종류별_사진_endpoint_는_cursor_pagination_응답을_200_으로_반환한다() throws Exception {
        given(this.raidRecordQueryService.findOfficialTrashPhotos(
                ArgumentMatchers.eq(RAID_UUID),
                ArgumentMatchers.eq(TrashReportType.CIGARETTE),
                ArgumentMatchers.isNull(),
                ArgumentMatchers.eq(20),
                ArgumentMatchers.eq(USER_ID),
                ArgumentMatchers.eq("USER")))
                .willReturn(stubTrashPhotoPage(true, "next-cursor-id"));

        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", RAID_ID)
                        .param("trashType", "CIGARETTE")
                        .with(authentication(userAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.raidId").value(RAID_ID))
                .andExpect(jsonPath("$.trashType").value("CIGARETTE"))
                .andExpect(jsonPath("$.photos").isArray())
                .andExpect(jsonPath("$.photos[0].photoId").value("photo-1"))
                .andExpect(jsonPath("$.photos[0].objectKey").value("photos/photo-1.jpg"))
                .andExpect(jsonPath("$.photos[0].visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.nextCursor").value("next-cursor-id"));
    }

    @Test
    @DisplayName("GET 종류별 사진 endpoint 의 빈 페이지는 photos=[] hasNext=false 로 반환한다")
    void GET_종류별_사진_endpoint_의_빈_페이지는_photos_빈_배열_hasNext_false_로_반환한다() throws Exception {
        given(this.raidRecordQueryService.findOfficialTrashPhotos(
                ArgumentMatchers.eq(RAID_UUID),
                ArgumentMatchers.eq(TrashReportType.PAPER),
                ArgumentMatchers.isNull(),
                ArgumentMatchers.eq(20),
                ArgumentMatchers.eq(USER_ID),
                ArgumentMatchers.eq("USER")))
                .willReturn(new RecordTrashPhotoCursorResponse(RAID_UUID, TrashReportType.PAPER, List.of(), null, false));

        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", RAID_ID)
                        .param("trashType", "PAPER")
                        .with(authentication(userAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos.length()").value(0))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    @DisplayName("GET 종류별 사진 endpoint 에서 raid 미존재 시 ENG_001 ProblemDetail 을 반환한다")
    void GET_종류별_사진_endpoint_에서_raid_미존재_시_ENG_001_ProblemDetail_을_반환한다() throws Exception {
        willThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND))
                .given(this.raidRecordQueryService).findOfficialTrashPhotos(
                        ArgumentMatchers.eq(RAID_UUID),
                        ArgumentMatchers.eq(TrashReportType.CIGARETTE),
                        ArgumentMatchers.isNull(),
                        ArgumentMatchers.anyInt(),
                        ArgumentMatchers.any(),
                        ArgumentMatchers.any());

        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", RAID_ID)
                        .param("trashType", "CIGARETTE")
                        .with(authentication(userAuth())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENG_001"));
    }

    @Test
    @DisplayName("GET 종류별 사진 endpoint 는 인증된 사용자 principal 의 userId 와 role 을 service 에 그대로 위임한다")
    void GET_종류별_사진_endpoint_는_userId_와_role_을_service_에_위임한다() throws Exception {
        given(this.raidRecordQueryService.findOfficialTrashPhotos(
                ArgumentMatchers.eq(RAID_UUID),
                ArgumentMatchers.eq(TrashReportType.CIGARETTE),
                ArgumentMatchers.isNull(),
                ArgumentMatchers.eq(20),
                ArgumentMatchers.eq(USER_ID),
                ArgumentMatchers.eq("ADMIN")))
                .willReturn(stubTrashPhotoPage(false, null));

        final UserPrincipal adminPrincipal = new UserPrincipal(USER_ID, "ADMIN", "ACTIVE", null);
        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", RAID_ID)
                        .param("trashType", "CIGARETTE")
                        .with(authentication(new UserAuthentication(adminPrincipal))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("GET 종류별 사진 endpoint 에 미지원 trashType 입력 시 400 을 반환한다")
    void GET_종류별_사진_endpoint_에_미지원_trashType_입력_시_400_을_반환한다() throws Exception {
        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", RAID_ID)
                        .param("trashType", "INVALID_TYPE")
                        .with(authentication(userAuth())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET 종류별 사진 endpoint 에 size=0 입력 시 400 을 반환한다")
    void GET_종류별_사진_endpoint_에_size_0_입력_시_400_을_반환한다() throws Exception {
        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", RAID_ID)
                        .param("trashType", "CIGARETTE")
                        .param("size", "0")
                        .with(authentication(userAuth())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET 종류별 사진 endpoint 에 size=51 입력 시 400 을 반환한다")
    void GET_종류별_사진_endpoint_에_size_51_입력_시_400_을_반환한다() throws Exception {
        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", RAID_ID)
                        .param("trashType", "CIGARETTE")
                        .param("size", "51")
                        .with(authentication(userAuth())))
                .andExpect(status().isBadRequest());
    }

    private static RecordTrashPhotoCursorResponse stubTrashPhotoPage(final boolean hasNext, final String nextCursor) {
        return new RecordTrashPhotoCursorResponse(
                RAID_UUID,
                TrashReportType.CIGARETTE,
                List.of(new TrashPhotoItem(
                        "photo-1",
                        "photos/photo-1.jpg",
                        "image/jpeg",
                        "PUBLIC",
                        Instant.parse("2026-05-01T10:00:00Z")
                )),
                hasNext ? nextCursor : null,
                hasNext
        );
    }

    @Test
    @DisplayName("GET 공식 기록 상세 응답에서 collectionByType 과 heatmap 이 빈 배열이어도 200 을 반환한다")
    void GET_공식_기록_상세_응답에서_collectionByType_과_heatmap_이_빈_배열이어도_200_을_반환한다() throws Exception {
        given(this.raidRecordQueryService.findOfficialDetail(RAID_UUID))
                .willReturn(stubOfficialRecordDetailEmpty());

        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", RAID_ID)
                        .with(authentication(userAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectionByType").isArray())
                .andExpect(jsonPath("$.collectionByType.length()").value(0))
                .andExpect(jsonPath("$.heatmap.tiles").isArray())
                .andExpect(jsonPath("$.heatmap.tiles.length()").value(0));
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

    @Test
    @DisplayName("GET 공식 기록 상세에서 location 이 null 인 경우 응답에 location 이 null 로 노출된다")
    void GET_official_record_detail_에서_location_이_null_인_경우_응답_location_이_null_로_노출된다() throws Exception {
        given(this.raidRecordQueryService.findOfficialDetail(RAID_UUID))
                .willReturn(stubOfficialRecordDetailWithoutLocation());

        this.mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", RAID_ID)
                        .with(authentication(userAuth())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.location").doesNotExist());
    }

    private static OfficialRecordDetailResponse stubOfficialRecordDetailEmpty() {
        return new OfficialRecordDetailResponse(
                RAID_UUID,
                RaidType.OFFICIAL,
                RaidStatus.COMPLETED,
                "공식 레이드 제목",
                "공식 레이드 설명",
                new Location("광장", 37.6, 127.1),
                Instant.parse("2026-05-01T09:00:00Z"),
                null, null,
                new Summary(0L, 0L, new UncollectedMetric(UncollectedStatus.NOT_AVAILABLE, null)),
                new Heatmap(List.of()),
                List.of()
        );
    }

    private static OfficialRecordDetailResponse stubOfficialRecordDetailWithoutLocation() {
        return new OfficialRecordDetailResponse(
                RAID_UUID,
                RaidType.OFFICIAL,
                RaidStatus.COMPLETED,
                "공식 레이드 제목",
                null,
                null,
                Instant.parse("2026-05-01T09:00:00Z"),
                null, null,
                new Summary(0L, 0L, new UncollectedMetric(UncollectedStatus.NOT_AVAILABLE, null)),
                new Heatmap(List.of()),
                List.of()
        );
    }

    private static OfficialRecordDetailResponse stubOfficialRecordDetail() {
        return new OfficialRecordDetailResponse(
                RAID_UUID,
                RaidType.OFFICIAL,
                RaidStatus.COMPLETED,
                "공식 레이드 제목",
                "공식 레이드 설명",
                new Location("광장", 37.6, 127.1),
                Instant.parse("2026-05-01T09:00:00Z"),
                Instant.parse("2026-05-01T09:30:00Z"),
                Instant.parse("2026-05-01T12:00:00Z"),
                new Summary(2L, 7L, new UncollectedMetric(UncollectedStatus.NOT_AVAILABLE, null)),
                new Heatmap(List.of(new OfficialRecordDetailResponse.HeatmapTile(
                        "15/27931/12831", 35.149, 126.9202, 3L
                ))),
                List.of(new CollectionByType(
                        TrashReportType.CIGARETTE, "담배꽁초", 3L, 42.9,
                        3L,
                        "/api/v1/raid-records/official/" + RAID_ID + "/trash-photos?trashType=CIGARETTE"
                ))
        );
    }

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }
}
