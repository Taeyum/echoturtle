package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 누적 랭킹 API 응답 DTO.
 *
 * @since 2026-05-17
 */
public final class CumulativeRankingResponse {

    private CumulativeRankingResponse() {
    }

    /**
     * 랭킹 단건 항목.
     *
     * @param userId     사용자 ID
     * @param rank       순위
     * @param score      점수
     * @param nickname   닉네임
     * @param snapshotAt 스냅샷 시각
     * @since 2026-05-17
     */
    public record RankingItem(
            UUID userId,
            int rank,
            int score,
            String nickname,
            Instant snapshotAt
    ) {

        /**
         * {@link CumulativeRankingSnapshot} 엔티티로부터 랭킹 항목을 생성한다.
         *
         * @param snapshot 스냅샷 엔티티
         * @return 랭킹 항목
         * @since 2026-05-17
         */
        public static RankingItem from(final CumulativeRankingSnapshot snapshot) {
            return new RankingItem(
                    snapshot.getUserId(),
                    snapshot.getRank(),
                    snapshot.getScore(),
                    snapshot.getNickname(),
                    snapshot.getSnapshotAt()
            );
        }
    }

    /**
     * 누적 랭킹 전체 응답 — 상위 N 명 목록 + 내 위치.
     *
     * @param top 상위 N 명 랭킹 목록
     * @param me  내 랭킹 (랭킹 없으면 null)
     * @since 2026-05-17
     */
    public record Result(
            List<RankingItem> top,
            RankingItem me
    ) {
    }
}
