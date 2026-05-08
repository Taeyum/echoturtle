package kr.echoturtle.monolithicapp.robotcollection.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationQueryService;
import kr.echoturtle.monolithicapp.engagement.application.RaidQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.robotcollection.domain.DensityLevel;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTile;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTileId;
import kr.echoturtle.monolithicapp.robotcollection.dto.HeatmapDetailResponse;
import kr.echoturtle.monolithicapp.robotcollection.error.RobotCollectionErrorCode;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.CollectionEventRepository;
import kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence.HeatmapRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;

/**
 * {@link HeatmapService} 단위 테스트.
 *
 * <p>레이드 존재 검증, uncollected null 반환, 타일 조회 분기, 쓰레기 유형 통계를 검증한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
class HeatmapServiceTest {

    @Mock
    private HeatmapRepository heatmapRepository;

    @Mock
    private CollectionEventRepository eventRepository;

    @Mock
    private RaidQueryService raidQueryService;

    @Mock
    private ParticipationQueryService participationQueryService;

    @InjectMocks
    private HeatmapService heatmapService;

    private UUID raidId;

    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
    }

    // ─── uncollected null 검증 ───────────────────────────────────────────────────

    @Nested
    @DisplayName("Stats.uncollected — 미지원 필드 null 반환")
    class UncollectedNullTest {

        @Test
        @DisplayName("[Happy] uncollected는 항상 null을 반환한다 — 미지원 필드")
        void uncollected_isNull() {
            final Raid raid = Raid.builder().id(raidId).build();
            given(raidQueryService.findById(raidId)).willReturn(Optional.of(raid));
            given(heatmapRepository.findByIdRaidId(raidId)).willReturn(Collections.emptyList());
            given(eventRepository.sumCountByRaidId(raidId)).willReturn(0L);
            given(participationQueryService.countActiveByRaidIds(anyList(), anyList()))
                    .willReturn(Map.of());
            given(eventRepository.aggregateByRaidTrashType(raidId)).willReturn(Collections.emptyList());

            final HeatmapDetailResponse response = heatmapService.detail(raidId, null, null);

            assertThat(response.summary().uncollected())
                    .as("uncollected는 미지원 상태이므로 null이어야 한다")
                    .isNull();
        }

        @Test
        @DisplayName("[Edge] 타일과 이벤트가 있어도 uncollected는 null이다")
        void uncollected_isNull_evenWithTiles() {
            final Raid raid = Raid.builder().id(raidId).build();
            final HeatmapTile tile = buildTile("14/13754/6215", LocalDate.now(), 10, DensityLevel.MEDIUM);

            given(raidQueryService.findById(raidId)).willReturn(Optional.of(raid));
            given(heatmapRepository.findByIdRaidId(raidId)).willReturn(List.of(tile));
            given(eventRepository.sumCountByRaidId(raidId)).willReturn(10L);
            given(participationQueryService.countActiveByRaidIds(anyList(), anyList()))
                    .willReturn(Map.of(raidId, 3L));
            given(eventRepository.aggregateByRaidTrashType(raidId)).willReturn(Collections.emptyList());

            final HeatmapDetailResponse response = heatmapService.detail(raidId, null, null);

            assertThat(response.summary().uncollected()).isNull();
        }
    }

    // ─── detail — Happy Path ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("detail — 레이드 히트맵 상세 조회")
    class DetailTest {

        @Test
        @DisplayName("[Happy] 날짜·유형 필터 없음 — 전체 타일 조회 후 정상 응답을 반환한다")
        void noFilter_returnAllTiles() {
            final Raid raid = Raid.builder().id(raidId).title("테스트 레이드").build();
            final HeatmapTile tile = buildTile("14/100/200", LocalDate.now(), 5, DensityLevel.MEDIUM);

            given(raidQueryService.findById(raidId)).willReturn(Optional.of(raid));
            given(heatmapRepository.findByIdRaidId(raidId)).willReturn(List.of(tile));
            given(eventRepository.sumCountByRaidId(raidId)).willReturn(5L);
            given(participationQueryService.countActiveByRaidIds(anyList(), anyList()))
                    .willReturn(Map.of(raidId, 2L));
            given(eventRepository.aggregateByRaidTrashType(raidId)).willReturn(Collections.emptyList());

            final HeatmapDetailResponse response = heatmapService.detail(raidId, null, null);

            assertThat(response.summary().totalCount()).isEqualTo(5L);
            assertThat(response.summary().participants()).isEqualTo(2L);
            assertThat(response.summary().tileCount()).isEqualTo(1);
            assertThat(response.tiles()).hasSize(1);
        }

        @Test
        @DisplayName("[Happy] 날짜 필터만 지정 — 해당 날짜 타일만 반환한다")
        void dateFilter_returnsDayTiles() {
            final LocalDate today = LocalDate.now();
            final Raid raid = Raid.builder().id(raidId).build();
            given(raidQueryService.findById(raidId)).willReturn(Optional.of(raid));
            given(heatmapRepository.findByIdRaidIdAndIdTileDay(raidId, today)).willReturn(Collections.emptyList());
            given(eventRepository.sumCountByRaidId(raidId)).willReturn(0L);
            given(participationQueryService.countActiveByRaidIds(anyList(), anyList())).willReturn(Map.of());
            given(eventRepository.aggregateByRaidTrashType(raidId)).willReturn(Collections.emptyList());

            final HeatmapDetailResponse response = heatmapService.detail(raidId, today, null);

            assertThat(response.date()).isEqualTo(today);
            assertThat(response.tiles()).isEmpty();
        }

        @Test
        @DisplayName("[Happy] 날짜·유형 모두 지정 — 필터된 타일을 반환한다")
        void dateAndTypeFilter_returnsFiltered() {
            final LocalDate today = LocalDate.now();
            final String trashType = "PLASTIC";
            final Raid raid = Raid.builder().id(raidId).build();
            given(raidQueryService.findById(raidId)).willReturn(Optional.of(raid));
            given(heatmapRepository.findByIdRaidIdAndIdTileDayAndIdTrashType(raidId, today, trashType))
                    .willReturn(Collections.emptyList());
            given(eventRepository.sumCountByRaidId(raidId)).willReturn(0L);
            given(participationQueryService.countActiveByRaidIds(anyList(), anyList())).willReturn(Map.of());
            given(eventRepository.aggregateByRaidTrashType(raidId)).willReturn(Collections.emptyList());

            final HeatmapDetailResponse response = heatmapService.detail(raidId, today, trashType);

            assertThat(response).isNotNull();
        }

        @Test
        @DisplayName("[Edge] 참여자가 없는 레이드 — participants는 0이다")
        void noParticipants_participantsIsZero() {
            final Raid raid = Raid.builder().id(raidId).build();
            given(raidQueryService.findById(raidId)).willReturn(Optional.of(raid));
            given(heatmapRepository.findByIdRaidId(raidId)).willReturn(Collections.emptyList());
            given(eventRepository.sumCountByRaidId(raidId)).willReturn(0L);
            given(participationQueryService.countActiveByRaidIds(anyList(), anyList())).willReturn(Map.of());
            given(eventRepository.aggregateByRaidTrashType(raidId)).willReturn(Collections.emptyList());

            final HeatmapDetailResponse response = heatmapService.detail(raidId, null, null);

            assertThat(response.summary().participants()).isZero();
        }
    }

    // ─── detail — Negative / Exception ──────────────────────────────────────────

    @Nested
    @DisplayName("detail — 예외 케이스")
    class DetailExceptionTest {

        @Test
        @DisplayName("[Negative] 존재하지 않는 raidId — RCL_001 예외가 발생한다")
        void unknownRaidId_throwsRcl001() {
            given(raidQueryService.findById(raidId)).willReturn(Optional.empty());

            assertThatThrownBy(() -> heatmapService.detail(raidId, null, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotCollectionErrorCode.RCL_001));
        }

        @Test
        @DisplayName("[Negative] 유효하지 않은 trashType — RCL_004 예외가 발생한다")
        void invalidTrashType_throwsRcl004() {
            assertThatThrownBy(() -> heatmapService.detail(raidId, null, "INVALID_TYPE"))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(RobotCollectionErrorCode.RCL_004));
        }

        @Test
        @DisplayName("[Negative] raidId가 null — NullPointerException이 발생한다")
        void nullRaidId_throwsNpe() {
            assertThatThrownBy(() -> heatmapService.detail(null, null, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    // ─── 헬퍼 ────────────────────────────────────────────────────────────────────

    private HeatmapTile buildTile(
            final String tileIdStr,
            final LocalDate tileDay,
            final int count,
            final DensityLevel density) {
        final HeatmapTileId id = new HeatmapTileId(tileIdStr, tileDay, this.raidId, "PLASTIC");
        return new HeatmapTile(id, 37.5, 127.0, count, density);
    }
}
