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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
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

    @InjectMocks
    private RaidRecordQueryService raidRecordQueryService;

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
