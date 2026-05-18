package kr.echoturtle.robotcollection.application;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.robotcollection.api.dto.HeatmapDetailResponse;
import kr.echoturtle.robotcollection.api.dto.HeatmapDetailResponse.HeatmapCell;
import kr.echoturtle.robotcollection.domain.HeatmapTile;
import kr.echoturtle.robotcollection.error.RobotCollectionErrorCode;
import kr.echoturtle.robotcollection.infrastructure.persistence.HeatmapTileRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 레이드별 히트맵 상세 조회 애플리케이션 서비스.
 *
 * <p>레이드 존재 여부를 {@code robot_collection.raid_view} projection 으로 검증한 후,
 * {@code heatmap_tiles} 에서 해당 레이드의 타일 목록을 조회하여 {@link HeatmapDetailResponse}를 조립한다.
 * intensity 는 레이드 내 최대 count 를 기준으로 0.0~1.0 으로 정규화된다.
 * 모든 메서드는 읽기 전용 트랜잭션으로 실행된다.</p>
 *
 * <p>monolithic {@code bbox} param 은 deprecated(since 2026-05-06) 이므로 본 서비스에서 지원하지 않는다.
 * 호출 시 query param 으로 전달되어도 응답 계산에 반영하지 않는다.</p>
 *
 * @since 2026-05-18
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HeatmapService {

    private final RaidViewRepository raidViewRepository;
    private final HeatmapTileRepository heatmapTileRepository;

    /**
     * 레이드 ID 기준 히트맵 상세 데이터를 조회한다.
     *
     * <p>{@code raid_view} 에 해당 raidId 가 없으면 {@link RobotCollectionErrorCode#RCL_001}(404) 예외를 던진다.
     * 히트맵 타일 데이터가 없으면 cells 를 빈 리스트로 반환하고 200 으로 응답한다 (empty raid 허용).
     * intensity 는 레이드 내 모든 셀의 최대 count 로 나눈 정규화 값이다.
     * 타일이 하나도 없으면 intensity 는 계산하지 않으며 cells 는 빈 리스트이다.</p>
     *
     * @param raidId 레이드 ID. null 이면 {@link NullPointerException}
     * @return 히트맵 상세 응답 DTO. never {@code null}
     * @throws BusinessException raidId 에 해당하는 레이드가 raid_view 에 없는 경우 (RCL_001, HTTP 404)
     * @since 2026-05-18
     */
    public HeatmapDetailResponse detail(final UUID raidId) {
        Objects.requireNonNull(raidId, "raidId 는 null 일 수 없습니다.");

        if (!this.raidViewRepository.existsById(raidId)) {
            throw new BusinessException(RobotCollectionErrorCode.RCL_001);
        }

        final List<HeatmapTile> tiles = this.heatmapTileRepository.findAllByRaidId(raidId);

        final List<HeatmapCell> cells = buildCells(tiles);

        return new HeatmapDetailResponse(raidId, cells, OffsetDateTime.now());
    }

    /**
     * 타일 목록으로부터 intensity 가 정규화된 {@link HeatmapCell} 목록을 생성한다.
     *
     * <p>intensity 는 {@code tile.count / maxCount} 로 산출된다.
     * maxCount 가 0 이거나 타일이 없으면 빈 리스트를 반환한다.</p>
     *
     * @param tiles 히트맵 타일 목록
     * @return 정규화된 셀 목록. never {@code null}
     */
    private static List<HeatmapCell> buildCells(final List<HeatmapTile> tiles) {
        if (tiles.isEmpty()) {
            return List.of();
        }

        final int maxCount = tiles.stream()
                .mapToInt(HeatmapTile::getCount)
                .max()
                .orElse(0);

        if (maxCount == 0) {
            return List.of();
        }

        return tiles.stream()
                .map(tile -> new HeatmapCell(
                        tile.getTileLat(),
                        tile.getTileLng(),
                        (double) tile.getCount() / maxCount,
                        tile.getCount()))
                .toList();
    }
}
