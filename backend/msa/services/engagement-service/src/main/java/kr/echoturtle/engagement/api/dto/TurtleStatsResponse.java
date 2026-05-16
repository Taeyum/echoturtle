package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.TurtleStats;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * 거북이 통계 응답 DTO 컨테이너.
 *
 * @since 2026-05-11
 */
public final class TurtleStatsResponse {

    private TurtleStatsResponse() {}

    /**
     * 거북이 통계 단건 응답 DTO.
     *
     * @param userId         사용자 ID
     * @param level          현재 레벨
     * @param exp            현재 경험치
     * @param expToNextLevel 다음 레벨까지 필요한 경험치 ({@code level * 100 - exp}, 최소 0)
     * @param totalPickups   총 수거 횟수
     * @param totalPoints    총 누적 포인트
     * @since 2026-05-11
     */
    public record Detail(
            UUID userId,
            int level,
            int exp,
            int expToNextLevel,
            int totalPickups,
            int totalPoints
    ) {
        /**
         * {@link TurtleStats} 도메인 엔티티를 응답 DTO 로 변환한다.
         *
         * <p>{@code expToNextLevel}은 monolithic 기준 임계값 공식({@code level * 100})으로 계산한다.</p>
         *
         * @param stats 거북이 통계 엔티티
         * @return Detail DTO
         * @since 2026-05-11
         */
        public static Detail from(final TurtleStats stats) {
            final int threshold = stats.getLevel() * 100;
            final int toNext = Math.max(0, threshold - stats.getExp());
            return new Detail(
                    stats.getUserId(),
                    stats.getLevel(),
                    stats.getExp(),
                    toNext,
                    stats.getTotalPickups(),
                    stats.getTotalPoints()
            );
        }
    }

    /**
     * 랭킹 항목 DTO.
     *
     * @param rank         순위
     * @param userId       사용자 ID
     * @param level        레벨
     * @param totalPickups 총 수거 횟수
     * @param totalPoints  총 누적 포인트
     * @since 2026-05-11
     */
    public record RankEntry(
            int rank,
            UUID userId,
            int level,
            int totalPickups,
            int totalPoints
    ) {}

    /**
     * 랭킹 목록 응답 DTO.
     *
     * @param entries 랭킹 항목 목록
     * @since 2026-05-11
     */
    public record Ranking(List<RankEntry> entries) {
        /**
         * 거북이 통계 목록을 랭킹 응답 DTO 로 변환한다.
         *
         * @param statsList 포인트 내림차순 정렬된 통계 목록
         * @return Ranking DTO
         * @since 2026-05-11
         */
        public static Ranking from(final List<TurtleStats> statsList) {
            final List<RankEntry> entries = IntStream.range(0, statsList.size())
                    .mapToObj(i -> {
                        final TurtleStats s = statsList.get(i);
                        return new RankEntry(
                                i + 1,
                                s.getUserId(),
                                s.getLevel(),
                                s.getTotalPickups(),
                                s.getTotalPoints()
                        );
                    })
                    .toList();
            return new Ranking(entries);
        }
    }
}
