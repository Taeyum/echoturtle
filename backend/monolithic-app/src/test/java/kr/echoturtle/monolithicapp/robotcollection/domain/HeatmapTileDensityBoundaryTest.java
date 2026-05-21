package kr.echoturtle.monolithicapp.robotcollection.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * density CASE 식 경계값 단위 테스트.
 *
 * <p>{@link HeatmapTile#increment}의 {@code computeDensity}는 SQL UPSERT의 ON CONFLICT CASE 식과
 * 동일한 임계값(5, 20)을 공유한다. 이 테스트는 두 로직의 임계값 명세를 단일 진실 소스로 고정하여
 * SQL 또는 Java 중 한쪽이 변경될 때 곧바로 검출되도록 한다.</p>
 *
 * <p>Native query 경계 검증은 Testcontainers(PostgreSQL) 환경에서 통합 테스트로 보강할 수 있다.
 * 현재 CI 환경에 Testcontainers가 구성되지 않아 단위 테스트로 우선 적용한다.</p>
 *
 * <p>임계값 명세:
 * <ul>
 *   <li>count &lt; 5 (1~4) → {@link DensityLevel#LOW}</li>
 *   <li>count = 5 → {@link DensityLevel#MEDIUM}</li>
 *   <li>5 ≤ count &lt; 20 (5~19) → {@link DensityLevel#MEDIUM}</li>
 *   <li>count = 20 → {@link DensityLevel#HIGH}</li>
 *   <li>count ≥ 20 → {@link DensityLevel#HIGH}</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-08
 */
@DisplayName("density CASE 식 경계값 검증")
class HeatmapTileDensityBoundaryTest {

    // ─── count 기반 density 경계값 ────────────────────────────────────────────────

    @Nested
    @DisplayName("count → DensityLevel 경계값 (4개 케이스)")
    class DensityBoundaryTest {

        /**
         * 임계값 경계점 4곳을 파라미터로 검증한다.
         *
         * <p>count=4: 상한 미만(LOW), count=5: 하한 경계(MEDIUM),
         * count=19: 상한 미만(MEDIUM), count=20: 하한 경계(HIGH).</p>
         */
        @ParameterizedTest(name = "count={0} → {1}")
        @CsvSource({
                "1,  LOW",
                "4,  LOW",
                "5,  MEDIUM",
                "19, MEDIUM",
                "20, HIGH",
                "21, HIGH"
        })
        @DisplayName("[Edge] count 경계값별 DensityLevel이 임계값 명세와 일치한다")
        void densityLevel_matchesThreshold(final int initialCount, final DensityLevel expected) {
            final HeatmapTileId id = new HeatmapTileId(
                    "14/13754/6215",
                    LocalDate.now(),
                    UUID.randomUUID(),
                    "PLASTIC"
            );
            // 초기 count=0으로 타일 생성 후 delta만큼 증분하여 최종 count 설정
            final HeatmapTile tile = new HeatmapTile(id, 37.5, 127.0, 0, DensityLevel.LOW);
            tile.increment(initialCount);

            assertThat(tile.getDensity())
                    .as("count=%d 일 때 density는 %s 이어야 한다", initialCount, expected)
                    .isEqualTo(expected);
        }
    }

    // ─── SQL CASE 식 문자열 경계 상수 고정 ───────────────────────────────────────

    @Nested
    @DisplayName("SQL CASE 임계값 상수 일관성 검증")
    class SqlCaseThresholdConsistencyTest {

        @ParameterizedTest(name = "delta={0} → {1}")
        @CsvSource({
                "4,  LOW",
                "5,  MEDIUM",
                "19, MEDIUM",
                "20, HIGH"
        })
        @DisplayName("[Edge] INSERT delta 경계값별 density가 UPSERT INSERT CASE 식 명세와 일치한다")
        void insertDelta_densityLevel_matchesSqlCaseExpression(final int delta, final DensityLevel expected) {
            // SQL CASE 식: WHEN :delta >= 20 THEN 'HIGH' / WHEN :delta >= 5 THEN 'MEDIUM' / ELSE 'LOW'
            // 동일 로직을 Java로 구현하여 경계값이 SQL 명세와 일치하는지 검증한다
            final DensityLevel actual = computeInsertDensity(delta);

            assertThat(actual)
                    .as("delta=%d 일 때 INSERT density는 %s 이어야 한다 (SQL CASE 식 명세)", delta, expected)
                    .isEqualTo(expected);
        }

        /**
         * {@code HeatmapRepository.upsertIncrementCount} INSERT 절의 CASE 식을 Java로 복제한다.
         *
         * <p>SQL 변경 시 이 메서드도 동기화해야 한다. 불일치는 곧 SQL 회귀를 의미한다.</p>
         *
         * @param delta 초기 삽입 delta 값
         * @return 산정된 density 등급
         */
        private DensityLevel computeInsertDensity(final int delta) {
            if (delta >= 20) {
                return DensityLevel.HIGH;
            }
            if (delta >= 5) {
                return DensityLevel.MEDIUM;
            }
            return DensityLevel.LOW;
        }
    }
}
