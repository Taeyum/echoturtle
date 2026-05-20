package kr.echoturtle.robotcollection.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드별 히트맵 상세 조회 응답 DTO.
 *
 * <p>{@code GET /api/v1/heatmaps/{raidId}} 응답에 사용된다.
 * cells 는 {@link HeatmapCell} 목록으로, 각 셀의 위도·경도·강도·카운트를 담는다.
 * intensity 는 레이드 내 최대 count 를 기준으로 0.0~1.0 으로 정규화된 값이다.
 * 수거 이벤트가 없는 경우 cells 는 빈 리스트를 반환한다.</p>
 *
 * <p>monolithic {@code bbox} query param 은 deprecated(since 2026-05-06, forRemoval=true) 이므로
 * 본 DTO 에 포함하지 않는다. bbox param 이 query string 으로 전달되어도 응답 계산에는 반영되지 않으며
 * 정상(200) 응답을 반환한다 — deprecated param 호환 정책.</p>
 *
 * @param raidId      레이드 ID
 * @param cells       히트맵 셀 목록. 수거 데이터가 없으면 빈 리스트. never {@code null}
 * @param generatedAt 응답 생성 시각 (UTC)
 * @since 2026-05-18
 */
public record HeatmapDetailResponse(
        UUID raidId,
        List<HeatmapCell> cells,
        OffsetDateTime generatedAt
) {

    /**
     * 히트맵 개별 셀 DTO.
     *
     * <p>타일 중심 좌표(lat/lng)와 수거 횟수(count), 정규화 강도(intensity)를 담는다.
     * intensity 는 레이드 내 모든 셀 중 최대 count 를 분모로 하여 0.0~1.0 으로 산출된다.
     * 최대 count 가 0 인 경우(수거 없음) intensity 는 0.0 이다.</p>
     *
     * @param lat       타일 중심 위도
     * @param lng       타일 중심 경도
     * @param intensity 정규화 강도 (0.0~1.0)
     * @param count     해당 셀의 누적 수거 횟수
     * @since 2026-05-18
     */
    public record HeatmapCell(
            double lat,
            double lng,
            double intensity,
            int count
    ) {
    }
}
