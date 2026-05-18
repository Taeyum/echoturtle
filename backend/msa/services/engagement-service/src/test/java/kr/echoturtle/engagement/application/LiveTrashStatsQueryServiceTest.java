package kr.echoturtle.engagement.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashPhotosResponse;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashStatsResponse;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LivePhotosResult;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.LiveStatsResult;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.PhotoItemView;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.RaidNotFoundUpstream;
import kr.echoturtle.engagement.application.port.RobotCollectionLiveTrashPort.TrashTypeCountView;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * LiveTrashStatsQueryService 단위 테스트.
 *
 * <p>{@link RobotCollectionLiveTrashPort} 를 Mock 하여 Sealed 결과 분기와
 * {@link BusinessException} 발생 경로를 검증한다.</p>
 *
 * @since 2026-05-18
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("LiveTrashStatsQueryService 단위 테스트")
class LiveTrashStatsQueryServiceTest {

    @Mock
    RobotCollectionLiveTrashPort robotCollectionPort;

    @InjectMocks
    LiveTrashStatsQueryService service;

    private static final UUID RAID_ID = UUID.randomUUID();
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-05-18T10:00:00+09:00");

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회")
    class HappyPath {

        @Test
        @DisplayName("findLiveStats — Ok 결과를 RaidLiveTrashStatsResponse 로 변환한다")
        void findLiveStats_ok_returnsResponse() {
            // given
            final List<TrashTypeCountView> items = List.of(
                    new TrashTypeCountView(1, "plastic", 10L),
                    new TrashTypeCountView(2, "glass", 3L)
            );
            when(robotCollectionPort.fetchLiveStats(eq(RAID_ID)))
                    .thenReturn(new LiveStatsResult.Ok(RAID_ID, 13L, items, NOW));

            // when
            final RaidLiveTrashStatsResponse response = service.findLiveStats(RAID_ID);

            // then
            assertThat(response.raidId()).isEqualTo(RAID_ID);
            assertThat(response.totalCount()).isEqualTo(13L);
            assertThat(response.collectionByType()).hasSize(2);
            assertThat(response.collectionByType().get(0).classId()).isEqualTo(1);
            assertThat(response.collectionByType().get(0).className()).isEqualTo("plastic");
            assertThat(response.collectionByType().get(0).count()).isEqualTo(10L);
            assertThat(response.updatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("findLiveTrashPhotos — Ok 결과를 RaidLiveTrashPhotosResponse 로 변환한다")
        void findLiveTrashPhotos_ok_returnsResponse() {
            // given
            final UUID detectionId = UUID.randomUUID();
            final List<PhotoItemView> photos = List.of(
                    new PhotoItemView(detectionId, 1, "plastic", "https://example.com/img.jpg", NOW)
            );
            when(robotCollectionPort.fetchLivePhotos(eq(RAID_ID), eq(1), eq(10)))
                    .thenReturn(new LivePhotosResult.Ok(RAID_ID, 1, photos));

            // when
            final RaidLiveTrashPhotosResponse response = service.findLiveTrashPhotos(RAID_ID, 1, 10);

            // then
            assertThat(response.raidId()).isEqualTo(RAID_ID);
            assertThat(response.classId()).isEqualTo(1);
            assertThat(response.photos()).hasSize(1);
            assertThat(response.photos().get(0).detectionId()).isEqualTo(detectionId);
            assertThat(response.photos().get(0).className()).isEqualTo("plastic");
            assertThat(response.photos().get(0).imageUrl()).isEqualTo("https://example.com/img.jpg");
        }

        @Test
        @DisplayName("findLiveStats — collectionByType 가 비어있으면 빈 목록을 반환한다")
        void findLiveStats_emptyItems_returnsEmptyList() {
            // given
            when(robotCollectionPort.fetchLiveStats(eq(RAID_ID)))
                    .thenReturn(new LiveStatsResult.Ok(RAID_ID, 0L, List.of(), NOW));

            // when
            final RaidLiveTrashStatsResponse response = service.findLiveStats(RAID_ID);

            // then
            assertThat(response.totalCount()).isZero();
            assertThat(response.collectionByType()).isEmpty();
        }

        @Test
        @DisplayName("findLiveTrashPhotos — photos 가 비어있으면 빈 목록을 반환한다")
        void findLiveTrashPhotos_emptyPhotos_returnsEmptyList() {
            // given
            when(robotCollectionPort.fetchLivePhotos(eq(RAID_ID), eq(2), eq(20)))
                    .thenReturn(new LivePhotosResult.Ok(RAID_ID, 2, List.of()));

            // when
            final RaidLiveTrashPhotosResponse response = service.findLiveTrashPhotos(RAID_ID, 2, 20);

            // then
            assertThat(response.photos()).isEmpty();
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 및 특수 상황")
    class EdgeCase {

        @Test
        @DisplayName("findLiveStats — 다수 클래스 항목도 순서를 보존하여 변환한다")
        void findLiveStats_multipleItems_preservesOrder() {
            // given
            final List<TrashTypeCountView> items = List.of(
                    new TrashTypeCountView(3, "metal", 7L),
                    new TrashTypeCountView(1, "plastic", 20L),
                    new TrashTypeCountView(5, "cigarette", 2L)
            );
            when(robotCollectionPort.fetchLiveStats(eq(RAID_ID)))
                    .thenReturn(new LiveStatsResult.Ok(RAID_ID, 29L, items, NOW));

            // when
            final RaidLiveTrashStatsResponse response = service.findLiveStats(RAID_ID);

            // then
            assertThat(response.collectionByType()).extracting(RaidLiveTrashStatsResponse.TrashTypeCount::classId)
                    .containsExactly(3, 1, 5);
        }

        @Test
        @DisplayName("findLiveTrashPhotos — size=50 상한값도 정상 처리한다")
        void findLiveTrashPhotos_maxSize_works() {
            // given
            when(robotCollectionPort.fetchLivePhotos(eq(RAID_ID), eq(1), eq(50)))
                    .thenReturn(new LivePhotosResult.Ok(RAID_ID, 1, List.of()));

            // when
            final RaidLiveTrashPhotosResponse response = service.findLiveTrashPhotos(RAID_ID, 1, 50);

            // then
            assertThat(response.photos()).isEmpty();
        }

        @Test
        @DisplayName("findLiveTrashPhotos — imageUrl null 항목도 그대로 반환한다")
        void findLiveTrashPhotos_nullImageUrl_passedThrough() {
            // given
            final UUID detectionId = UUID.randomUUID();
            final List<PhotoItemView> photos = List.of(
                    new PhotoItemView(detectionId, 1, "plastic", null, NOW)
            );
            when(robotCollectionPort.fetchLivePhotos(eq(RAID_ID), eq(1), eq(5)))
                    .thenReturn(new LivePhotosResult.Ok(RAID_ID, 1, photos));

            // when
            final RaidLiveTrashPhotosResponse response = service.findLiveTrashPhotos(RAID_ID, 1, 5);

            // then
            assertThat(response.photos().get(0).imageUrl()).isNull();
        }
    }

    // ─── Negative ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 경로")
    class NegativeCase {

        @Test
        @DisplayName("findLiveStats — RaidNotFoundUpstream 이면 ENG_001 BusinessException 을 던진다")
        void findLiveStats_notFound_throwsBusinessException() {
            // given
            when(robotCollectionPort.fetchLiveStats(eq(RAID_ID)))
                    .thenReturn(new RaidNotFoundUpstream());

            // when / then
            assertThatThrownBy(() -> service.findLiveStats(RAID_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(EngagementErrorCode.RAID_NOT_FOUND);
                    });
        }

        @Test
        @DisplayName("findLiveTrashPhotos — RaidNotFoundUpstream 이면 ENG_001 BusinessException 을 던진다")
        void findLiveTrashPhotos_notFound_throwsBusinessException() {
            // given
            when(robotCollectionPort.fetchLivePhotos(eq(RAID_ID), eq(1), eq(20)))
                    .thenReturn(new RaidNotFoundUpstream());

            // when / then
            assertThatThrownBy(() -> service.findLiveTrashPhotos(RAID_ID, 1, 20))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(EngagementErrorCode.RAID_NOT_FOUND);
                    });
        }

        @Test
        @DisplayName("findLiveStats — 존재하지 않는 raidId 도 포트 위임 결과에 따라 예외를 던진다")
        void findLiveStats_unknownRaidId_throwsBusinessException() {
            // given
            final UUID unknownId = UUID.fromString("00000000-0000-0000-0000-000000000000");
            when(robotCollectionPort.fetchLiveStats(eq(unknownId)))
                    .thenReturn(new RaidNotFoundUpstream());

            // when / then
            assertThatThrownBy(() -> service.findLiveStats(unknownId))
                    .isInstanceOf(BusinessException.class);
        }
    }
}
