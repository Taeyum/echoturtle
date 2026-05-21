package kr.echoturtle.monolithicapp.robotcollection.dto;

import kr.echoturtle.monolithicapp.robotcollection.domain.DensityLevel;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 레이드별 히트맵 상세 조회 응답 DTO.
 *
 * <p>타일 목록과 요약 통계를 함께 반환한다.</p>
 *
 * @param raidId           레이드 ID
 * @param raidTitle        레이드 제목
 * @param date             조회 기준 날짜 (null이면 전체 기간)
 * @param summary          요약 통계
 * @param tiles            히트맵 포인트 목록
 * @param collectionByType 쓰레기 유형별 집계
 * @since 2026-04-23
 */
public record HeatmapDetailResponse(
        UUID raidId,
        String raidTitle,
        LocalDate date,
        Stats summary,
        List<HeatmapPoint> tiles,
        List<TrashTypeStat> collectionByType
) {

    /**
     * 히트맵 포인트 DTO — 타일 위치, 수거 횟수, 밀도 등급.
     *
     * @param tileId    타일 식별자
     * @param latitude  타일 중심 위도
     * @param longitude 타일 중심 경도
     * @param count     수거 횟수
     * @param density   밀도 등급
     * @since 2026-04-23
     */
    public record HeatmapPoint(
            String tileId,
            double latitude,
            double longitude,
            int count,
            DensityLevel density
    ) {

        /**
         * {@link HeatmapTile} Entity로부터 {@link HeatmapPoint}를 생성한다.
         *
         * @param tile 히트맵 타일 Entity
         * @return 변환된 DTO
         * @since 2026-04-23
         */
        public static HeatmapPoint from(final HeatmapTile tile) {
            return new HeatmapPoint(
                    tile.getId().getTileId(),
                    tile.getTileLat(),
                    tile.getTileLng(),
                    tile.getCount(),
                    tile.getDensity()
            );
        }
    }

    /**
     * 레이드 수거 요약 통계 DTO.
     *
     * @param totalCount   총 수거 개수
     * @param participants 참여자 수
     * @param tileCount    집계된 타일 수
     * @param uncollected  미수거 항목 수. 현재 미지원 — 후속 작업 시 활성화 예정. {@code null}로 반환된다
     * @since 2026-04-23
     */
    public record Stats(
            long totalCount,
            long participants,
            int tileCount,
            Long uncollected
    ) {
    }

    /**
     * 쓰레기 유형별 수거 집계 DTO.
     *
     * @param type    쓰레기 유형 문자열
     * @param count   수거 횟수
     * @param percent 전체 대비 비율 (소수점 1자리)
     * @since 2026-04-23
     */
    public record TrashTypeStat(
            String type,
            long count,
            BigDecimal percent
    ) {

        /**
         * 수거 횟수와 전체 합계로 비율을 계산하여 {@link TrashTypeStat}를 생성한다.
         *
         * <p>전체가 0이면 percent를 0.0으로 설정한다.</p>
         *
         * @param type  쓰레기 유형
         * @param count 수거 횟수
         * @param total 전체 수거 횟수
         * @return 비율이 계산된 DTO
         * @since 2026-04-23
         */
        public static TrashTypeStat of(final String type, final long count, final long total) {
            final BigDecimal percent;
            if (total == 0) {
                percent = BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
            } else {
                percent = BigDecimal.valueOf(count)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
            }
            return new TrashTypeStat(type, count, percent);
        }
    }
}
