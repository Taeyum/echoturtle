package kr.echoturtle.monolithicapp.engagement.application;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.engagement.application.port.RecordPhotoQueryPort;
import kr.echoturtle.monolithicapp.engagement.application.port.RecordPhotoQueryPort.RecordTrashPhotoPage;
import kr.echoturtle.monolithicapp.engagement.application.port.RecordPhotoQueryPort.RecordTrashPhotoView;
import kr.echoturtle.monolithicapp.engagement.dto.RecordTrashPhotoCursorResponse;
import kr.echoturtle.monolithicapp.iot.application.port.out.TrashDetectionRepository;
import kr.echoturtle.monolithicapp.robotcollection.domain.DensityLevel;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTile;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTileId;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.CollectionEventRepository;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/**
 * {@link RaidRecordQueryService} 단위 테스트.
 *
 * <p>Mockito 기반으로 repository stub 을 주입하여 서비스의 조립 로직과 필터링 규칙을 검증한다.
 * 종류별 detection 수량 집계는 {@link TrashDetectionRepository#aggregateByRaidClassId(UUID)} stub 으로 검증한다.
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
class RaidRecordQueryServiceTest {

    private static final UUID RAID_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final OffsetDateTime SCHEDULED_AT = OffsetDateTime.parse("2026-05-01T09:00:00Z");

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private HeatmapRepository heatmapRepository;

    @Mock
    private CollectionEventRepository collectionEventRepository;

    @Mock
    private TrashDetectionRepository trashDetectionRepository;

    @Mock
    private RecordPhotoQueryPort recordPhotoQueryPort;

    @InjectMocks
    private RaidRecordQueryService raidRecordQueryService;

    @org.junit.jupiter.api.BeforeEach
    void setUpDefaultMocks() {
        // 기존 happy path 들이 photoCount 검증을 하지 않으므로 default lenient stub 으로 0 반환.
        // 명시 검증이 필요한 case 는 각 test 에서 override.
        lenient().when(recordPhotoQueryPort.count(any(UUID.class), any(TrashReportType.class))).thenReturn(0L);
    }

    // ---------------------------------------------------------------------------
    // Happy Path
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("OFFICIAL_COMPLETED raid 상세 조회 시 정상 응답을 반환한다")
        void OFFICIAL_COMPLETED_raid_상세_조회_시_정상_응답을_반환한다() {
            // given
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(5L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(10L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID))
                    .willReturn(aggregateList(detectionRow(0, "cigarette", 10L)));
            given(heatmapRepository.findByIdRaidId(RAID_ID))
                    .willReturn(List.of(heatmapTile("15/27931/12831", 35.1, 126.9, 3)));

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.raidId()).isEqualTo(RAID_ID);
            assertThat(response.type()).isEqualTo(RaidType.OFFICIAL);
            assertThat(response.status()).isEqualTo(RaidStatus.COMPLETED);
            assertThat(response.summary().participantCount()).isEqualTo(5L);
            assertThat(response.summary().collectedCount()).isEqualTo(10L);
            assertThat(response.location()).isNotNull();
            assertThat(response.location().name()).isEqualTo("한강공원");
        }

        @Test
        @DisplayName("collectionByType 의 photoCount 와 photosEndpoint 가 활성화된다")
        void collectionByType_의_photoCount_와_photosEndpoint_가_활성화된다() {
            // given
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(eq(RAID_ID), org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(1L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(1L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID))
                    .willReturn(aggregateList(detectionRow(0, "cigarette", 5L)));
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());
            given(recordPhotoQueryPort.count(RAID_ID, TrashReportType.CIGARETTE)).willReturn(7L);

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.collectionByType()).hasSize(1);
            final OfficialRecordDetailResponse.CollectionByType entry = response.collectionByType().get(0);
            assertThat(entry.type()).isEqualTo(TrashReportType.CIGARETTE);
            assertThat(entry.photoCount()).isEqualTo(7L);
            assertThat(entry.photosEndpoint())
                    .isEqualTo("/api/v1/raid-records/official/" + RAID_ID + "/trash-photos?trashType=CIGARETTE");
        }

        @Test
        @DisplayName("9 종 IoT class 모두 collectionByType 에 등장 가능하다")
        void 모든_9종_class_가_collectionByType_에_등장_가능하다() {
            // given — 9 종 IoT class_id 0~8 모두 입력
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(3L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(45L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID))
                    .willReturn(aggregateList(
                            detectionRow(0, "cigarette", 10L),
                            detectionRow(1, "bottle_cap", 5L),
                            detectionRow(2, "plastic_bag", 4L),
                            detectionRow(3, "paper", 3L),
                            detectionRow(4, "plastic_bottle", 8L),
                            detectionRow(5, "can", 6L),
                            detectionRow(6, "plastic_container", 4L),
                            detectionRow(7, "styrofoam", 3L),
                            detectionRow(8, "glass_bottle", 2L)
                    ));
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.collectionByType()).hasSize(9);
            final var types = response.collectionByType().stream()
                    .map(OfficialRecordDetailResponse.CollectionByType::type)
                    .toList();
            assertThat(types).containsExactlyInAnyOrder(
                    TrashReportType.CIGARETTE,
                    TrashReportType.BOTTLE_CAP,
                    TrashReportType.PLASTIC_BAG,
                    TrashReportType.PAPER,
                    TrashReportType.PLASTIC_BOTTLE,
                    TrashReportType.CAN,
                    TrashReportType.PLASTIC_CONTAINER,
                    TrashReportType.STYROFOAM,
                    TrashReportType.GLASS_BOTTLE
            );
        }

        @Test
        @DisplayName("percent 합계가 detection total 기준으로 정규화된다")
        void percent_합계가_detection_total_기준으로_정규화된다() {
            // given — total=10, 두 종 각 5 → percent 50.0 / 50.0
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(2L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(0L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID))
                    .willReturn(aggregateList(
                            detectionRow(4, "plastic_bottle", 5L),
                            detectionRow(5, "can", 5L)
                    ));
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then — 5/10 = 50.0, 5/10 = 50.0
            assertThat(response.collectionByType()).hasSize(2);
            response.collectionByType().forEach(entry ->
                    assertThat(entry.percent()).isEqualTo(50.0d));
        }
    }

    // ---------------------------------------------------------------------------
    // Edge Cases
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Edge Cases")
    class EdgeCases {

        @Test
        @DisplayName("vision 미지원 class_id 는 collectionByType 에 누락된다")
        void vision_미지원_class_id_는_collectionByType_에_누락된다() {
            // given — class_id=99 는 9종 enum 미정의 (forward-compat)
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(1L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(0L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID))
                    .willReturn(aggregateList(
                            detectionRow(99, "future_class", 7L),
                            detectionRow(0, "cigarette", 3L)
                    ));
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then — class_id=99 row 는 스킵, CIGARETTE 만 응답에 등장. percent 분모도 미지원 row 제외 → 100.0%
            assertThat(response.collectionByType()).hasSize(1);
            assertThat(response.collectionByType().get(0).type()).isEqualTo(TrashReportType.CIGARETTE);
            assertThat(response.collectionByType().get(0).count()).isEqualTo(3L);
            assertThat(response.collectionByType().get(0).percent()).isEqualTo(100.0d);
        }

        @Test
        @DisplayName("aggregate 가 빈 경우 collectionByType 은 빈 리스트를 반환한다")
        void aggregate_가_빈_경우_collectionByType_은_빈_리스트를_반환한다() {
            // given
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(2L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(0L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID))
                    .willReturn(List.of());
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.collectionByType()).isEmpty();
        }

        @Test
        @DisplayName("heatmap tile 이 없으면 빈 리스트를 반환한다")
        void heatmap_tile_이_없으면_빈_리스트를_반환한다() {
            // given
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(2L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(0L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID))
                    .willReturn(List.of());
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.heatmap().tiles()).isEmpty();
        }

        @Test
        @DisplayName("같은 tileId 의 여러 trashType 행은 count 합산되고 좌표는 첫 행 기준이다")
        void 같은_tileId_의_여러_trashType_행은_count_합산되고_좌표는_첫_행_기준이다() {
            // given
            final String tileId = "15/27931/12831";
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(3L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(7L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID)).willReturn(List.of());
            given(heatmapRepository.findByIdRaidId(RAID_ID))
                    .willReturn(List.of(
                            heatmapTileWithId(tileId, "PLASTIC", 35.149, 126.9202, 3),
                            heatmapTileWithId(tileId, "METAL", 99.999, 99.999, 4)
                    ));

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.heatmap().tiles()).hasSize(1);
            final OfficialRecordDetailResponse.HeatmapTile tile = response.heatmap().tiles().get(0);
            assertThat(tile.tileId()).isEqualTo(tileId);
            assertThat(tile.count()).isEqualTo(7L);
            assertThat(tile.latitude()).isEqualTo(35.149);
            assertThat(tile.longitude()).isEqualTo(126.9202);
        }

        @Test
        @DisplayName("raid 의 location 이 부분 null 이면 응답 location 은 null 이다")
        void raid_의_location_이_부분_null_이면_응답_location_은_null_이다() {
            // given — locationName 만 null, &&-단락으로 lat/lng 는 호출되지 않는다
            final Raid raid = mock(Raid.class);
            given(raid.getId()).willReturn(RAID_ID);
            given(raid.getRaidType()).willReturn(RaidType.OFFICIAL);
            given(raid.getStatus()).willReturn(RaidStatus.COMPLETED);
            given(raid.getTitle()).willReturn("공식 레이드");
            given(raid.getDescription()).willReturn(null);
            given(raid.getLocationName()).willReturn(null);
            given(raid.getScheduledAt()).willReturn(SCHEDULED_AT);
            given(raid.getStartAt()).willReturn(null);
            given(raid.getEndAt()).willReturn(null);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(0L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(0L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID)).willReturn(List.of());
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.location()).isNull();
        }

        @Test
        @DisplayName("raid 의 location 이 모두 채워져 있으면 응답 location 은 채워진다")
        void raid_의_location_이_모두_채워져_있으면_응답_location_은_채워진다() {
            // given
            final Raid raid = mock(Raid.class);
            given(raid.getId()).willReturn(RAID_ID);
            given(raid.getRaidType()).willReturn(RaidType.OFFICIAL);
            given(raid.getStatus()).willReturn(RaidStatus.COMPLETED);
            given(raid.getTitle()).willReturn("공식 레이드");
            given(raid.getDescription()).willReturn(null);
            given(raid.getLocationName()).willReturn("한강공원");
            given(raid.getLocationLat()).willReturn(37.5);
            given(raid.getLocationLng()).willReturn(127.0);
            given(raid.getScheduledAt()).willReturn(SCHEDULED_AT);
            given(raid.getStartAt()).willReturn(null);
            given(raid.getEndAt()).willReturn(null);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.countByRaidIdAndStatusIn(
                    org.mockito.ArgumentMatchers.eq(RAID_ID),
                    org.mockito.ArgumentMatchers.anyList()))
                    .willReturn(0L);
            given(collectionEventRepository.sumCountByRaidId(RAID_ID)).willReturn(0L);
            given(trashDetectionRepository.aggregateByRaidClassId(RAID_ID)).willReturn(List.of());
            given(heatmapRepository.findByIdRaidId(RAID_ID)).willReturn(List.of());

            // when
            final OfficialRecordDetailResponse response = raidRecordQueryService.findOfficialDetail(RAID_ID);

            // then
            assertThat(response.location()).isNotNull();
            assertThat(response.location().name()).isEqualTo("한강공원");
            assertThat(response.location().lat()).isEqualTo(37.5);
            assertThat(response.location().lng()).isEqualTo(127.0);
        }
    }

    // ---------------------------------------------------------------------------
    // Negative
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative")
    class Negative {

        @Test
        @DisplayName("존재하지 않는 raidId 는 RAID_NOT_FOUND 를 던진다")
        void 존재하지_않는_raidId_는_RAID_NOT_FOUND_를_던진다() {
            // given
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> raidRecordQueryService.findOfficialDetail(RAID_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode().code())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND.code()));
        }

        @Test
        @DisplayName("CITIZEN 타입 raid 는 RAID_NOT_FOUND 를 던진다")
        void CITIZEN_타입_raid_는_RAID_NOT_FOUND_를_던진다() {
            // given
            final Raid citizenRaid = Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.CITIZEN)
                    .status(RaidStatus.COMPLETED)
                    .title("시민 레이드")
                    .scheduledAt(SCHEDULED_AT)
                    .build();
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(citizenRaid));

            // when / then
            assertThatThrownBy(() -> raidRecordQueryService.findOfficialDetail(RAID_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode().code())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND.code()));
        }

        @Test
        @DisplayName("SCHEDULED 상태 raid 는 RAID_NOT_FOUND 를 던진다")
        void SCHEDULED_상태_raid_는_RAID_NOT_FOUND_를_던진다() {
            // given
            final Raid scheduledRaid = Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.OFFICIAL)
                    .status(RaidStatus.SCHEDULED)
                    .title("공식 레이드")
                    .scheduledAt(SCHEDULED_AT)
                    .build();
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(scheduledRaid));

            // when / then
            assertThatThrownBy(() -> raidRecordQueryService.findOfficialDetail(RAID_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode().code())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND.code()));
        }
    }

    // ---------------------------------------------------------------------------
    // findOfficialTrashPhotos
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("findOfficialTrashPhotos")
    class FindOfficialTrashPhotos {

        private static final UUID HOST_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
        private static final UUID PARTICIPANT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
        private static final UUID OUTSIDER_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");

        @Test
        @DisplayName("정상 raid 와 trashType 으로 호출 시 port 응답을 매핑한 cursor pagination 응답을 반환한다")
        void 정상_호출_시_cursor_pagination_응답을_반환한다() {
            // given
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            final RecordTrashPhotoView view = new RecordTrashPhotoView(
                    "link-1", "photo-1", "photos/p1.jpg", "image/jpeg",
                    "PUBLIC", Instant.parse("2026-05-01T10:00:00Z"),
                    Instant.parse("2026-05-01T11:00:00Z")
            );
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(List.of(view), "next-cursor", true));

            // when — anonymous 호출이지만 PUBLIC 만 있어 차단 없음
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, null, null);

            // then
            assertThat(response.raidId()).isEqualTo(RAID_ID);
            assertThat(response.trashType()).isEqualTo(TrashReportType.CIGARETTE);
            assertThat(response.photos()).hasSize(1);
            assertThat(response.photos().get(0).photoId()).isEqualTo("photo-1");
            assertThat(response.photos().get(0).visibility()).isEqualTo("PUBLIC");
            assertThat(response.hasNext()).isTrue();
            assertThat(response.nextCursor()).isEqualTo("next-cursor");
        }

        @Test
        @DisplayName("port 가 빈 페이지를 반환하면 photos=[] hasNext=false nextCursor=null 응답을 반환한다")
        void port_가_빈_페이지를_반환하면_빈_응답을_반환한다() {
            // given
            final Raid raid = officialCompletedRaidWithLocation("공식 레이드", "한강공원", 37.5, 127.0);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.PAPER, null, 20))
                    .willReturn(new RecordTrashPhotoPage(List.of(), null, false));

            // when
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.PAPER, null, 20, null, null);

            // then
            assertThat(response.photos()).isEmpty();
            assertThat(response.hasNext()).isFalse();
            assertThat(response.nextCursor()).isNull();
        }

        @Test
        @DisplayName("존재하지 않는 raidId 는 RAID_NOT_FOUND 를 던지고 port 호출은 발생하지 않는다")
        void 존재하지_않는_raidId_는_RAID_NOT_FOUND_를_던진다() {
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> raidRecordQueryService.findOfficialTrashPhotos(
                    RAID_ID, TrashReportType.CIGARETTE, null, 20, null, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode().code())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND.code()));
        }

        @Test
        @DisplayName("raidId 가 null 이면 NullPointerException 을 던진다")
        void raidId_가_null_이면_NullPointerException_을_던진다() {
            assertThatThrownBy(() -> raidRecordQueryService.findOfficialTrashPhotos(
                    null, TrashReportType.CIGARETTE, null, 20, null, null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("trashType 이 null 이면 NullPointerException 을 던진다")
        void trashType_이_null_이면_NullPointerException_을_던진다() {
            assertThatThrownBy(() -> raidRecordQueryService.findOfficialTrashPhotos(
                    RAID_ID, null, null, 20, null, null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("anonymous 호출은 RAID_ONLY 항목을 응답에서 제거하고 PUBLIC 만 반환한다")
        void anonymous_호출은_RAID_ONLY_항목을_제거한다() {
            // given
            final Raid raid = officialCompletedRaidWithCreator(HOST_ID);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(
                            List.of(view("photo-pub", "PUBLIC"), view("photo-prv", "RAID_ONLY")),
                            "next", true));

            // when — requesterId/Role 모두 null
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, null, null);

            // then — RAID_ONLY 제거됨, 옵션 A 정책 적용. hasNext/nextCursor 는 port 결과 유지
            assertThat(response.photos()).hasSize(1);
            assertThat(response.photos().get(0).photoId()).isEqualTo("photo-pub");
            assertThat(response.hasNext()).isTrue();
            assertThat(response.nextCursor()).isEqualTo("next");
        }

        @Test
        @DisplayName("인증된 비참여자 호출은 RAID_ONLY 항목을 응답에서 제거한다")
        void 인증_비참여자_호출은_RAID_ONLY_항목을_제거한다() {
            // given
            final Raid raid = officialCompletedRaidWithCreator(HOST_ID);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(RAID_ID, OUTSIDER_ID)).willReturn(false);
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(
                            List.of(view("photo-pub", "PUBLIC"), view("photo-prv", "RAID_ONLY")),
                            null, false));

            // when
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, OUTSIDER_ID, "USER");

            // then — RAID_ONLY 제거됨, 빈 페이지 가능
            assertThat(response.photos()).hasSize(1);
            assertThat(response.photos().get(0).visibility()).isEqualTo("PUBLIC");
        }

        @Test
        @DisplayName("호스트 호출은 RAID_ONLY 항목을 응답에 포함한다")
        void 호스트_호출은_RAID_ONLY_항목을_포함한다() {
            // given
            final Raid raid = officialCompletedRaidWithCreator(HOST_ID);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(
                            List.of(view("photo-pub", "PUBLIC"), view("photo-prv", "RAID_ONLY")),
                            null, false));

            // when — host 본인 호출, ParticipationRepository 호출 없이도 통과
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, HOST_ID, "USER");

            // then — 둘 다 포함
            assertThat(response.photos()).hasSize(2);
        }

        @Test
        @DisplayName("active participation 호출은 RAID_ONLY 항목을 응답에 포함한다")
        void 참여자_호출은_RAID_ONLY_항목을_포함한다() {
            // given
            final Raid raid = officialCompletedRaidWithCreator(HOST_ID);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(RAID_ID, PARTICIPANT_ID)).willReturn(true);
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(
                            List.of(view("photo-pub", "PUBLIC"), view("photo-prv", "RAID_ONLY")),
                            null, false));

            // when
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, PARTICIPANT_ID, "USER");

            // then
            assertThat(response.photos()).hasSize(2);
        }

        @Test
        @DisplayName("ADMIN 호출은 비참여자라도 RAID_ONLY 항목을 응답에 포함한다")
        void ADMIN_호출은_RAID_ONLY_항목을_포함한다() {
            // given — ParticipationRepository stub 없음 (ADMIN 우회로 호출 자체가 발생하지 않아야 함)
            final Raid raid = officialCompletedRaidWithCreator(HOST_ID);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(
                            List.of(view("photo-pub", "PUBLIC"), view("photo-prv", "RAID_ONLY")),
                            null, false));

            // when
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, OUTSIDER_ID, "ADMIN");

            // then
            assertThat(response.photos()).hasSize(2);
        }

        @Test
        @DisplayName("SUPER_ADMIN 호출도 비참여자라도 RAID_ONLY 항목을 응답에 포함한다")
        void SUPER_ADMIN_호출은_RAID_ONLY_항목을_포함한다() {
            // given
            final Raid raid = officialCompletedRaidWithCreator(HOST_ID);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(
                            List.of(view("photo-pub", "PUBLIC"), view("photo-prv", "RAID_ONLY")),
                            null, false));

            // when
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, OUTSIDER_ID, "SUPER_ADMIN");

            // then
            assertThat(response.photos()).hasSize(2);
        }

        @Test
        @DisplayName("비참여자 호출 + 페이지가 모두 RAID_ONLY 인 경우 photos=[] hasNext=true 빈 페이지를 반환할 수 있다")
        void 비참여자_호출_시_모두_RAID_ONLY_면_빈_페이지를_반환한다() {
            // given — 옵션 A 의 단점 (빈 페이지)
            final Raid raid = officialCompletedRaidWithCreator(HOST_ID);
            given(raidRepository.findById(RAID_ID)).willReturn(Optional.of(raid));
            given(participationRepository.existsByRaidIdAndUserId(RAID_ID, OUTSIDER_ID)).willReturn(false);
            given(recordPhotoQueryPort.query(RAID_ID, TrashReportType.CIGARETTE, null, 20))
                    .willReturn(new RecordTrashPhotoPage(
                            List.of(view("p1", "RAID_ONLY"), view("p2", "RAID_ONLY")),
                            "next", true));

            // when
            final RecordTrashPhotoCursorResponse response =
                    raidRecordQueryService.findOfficialTrashPhotos(
                            RAID_ID, TrashReportType.CIGARETTE, null, 20, OUTSIDER_ID, "USER");

            // then — 빈 photos 지만 hasNext/nextCursor 는 port 결과 유지
            assertThat(response.photos()).isEmpty();
            assertThat(response.hasNext()).isTrue();
            assertThat(response.nextCursor()).isEqualTo("next");
        }

        private Raid officialCompletedRaidWithCreator(final UUID creatorId) {
            return Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.OFFICIAL)
                    .status(RaidStatus.COMPLETED)
                    .title("공식 레이드")
                    .creatorId(creatorId)
                    .scheduledAt(SCHEDULED_AT)
                    .build();
        }

        private RecordTrashPhotoView view(final String photoId, final String visibility) {
            return new RecordTrashPhotoView(
                    "link-" + photoId, photoId, "photos/" + photoId + ".jpg", "image/jpeg",
                    visibility, Instant.parse("2026-05-01T10:00:00Z"),
                    Instant.parse("2026-05-01T11:00:00Z")
            );
        }
    }

    // ---------------------------------------------------------------------------
    // Helper
    // ---------------------------------------------------------------------------

    private static Raid officialCompletedRaidWithLocation(
            final String title,
            final String locationName,
            final double lat,
            final double lng) {
        return Raid.builder()
                .id(RAID_ID)
                .raidType(RaidType.OFFICIAL)
                .status(RaidStatus.COMPLETED)
                .title(title)
                .locationName(locationName)
                .locationLat(lat)
                .locationLng(lng)
                .scheduledAt(SCHEDULED_AT)
                .build();
    }

    private static HeatmapTile heatmapTile(
            final String tileId, final double lat, final double lng, final int count) {
        return heatmapTileWithId(tileId, "PLASTIC", lat, lng, count);
    }

    private static HeatmapTile heatmapTileWithId(
            final String tileId,
            final String trashType,
            final double lat,
            final double lng,
            final int count) {
        final HeatmapTileId id = new HeatmapTileId(tileId, LocalDate.of(2026, 5, 1), RAID_ID, trashType);
        return new HeatmapTile(id, lat, lng, count, DensityLevel.LOW);
    }

    /**
     * {@code aggregateByRaidClassId} stub 용 단일 행을 생성한다.
     *
     * @param classId   IoT trash class id (0~8)
     * @param className IoT canonical class name (예: "cigarette")
     * @param count     detection 합계
     * @return {@code Object[]{classId, className, count}} 배열
     */
    private static Object[] detectionRow(final int classId, final String className, final long count) {
        return new Object[]{classId, className, count};
    }

    /**
     * {@code List<Object[]>} 가변인자 버전 생성 helper.
     *
     * @param rows 집계 행 배열 가변인자
     * @return 타입 명시된 {@code List<Object[]>}
     */
    private static List<Object[]> aggregateList(final Object[]... rows) {
        final List<Object[]> list = new ArrayList<>();
        for (final Object[] row : rows) {
            list.add(row);
        }
        return list;
    }
}
