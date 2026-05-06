package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 누적 랭킹 응답 DTO.
 *
 * <p>{@code nickname}은 UserService.findById 배치 조회로 N+1을 방지한다.</p>
 *
 * @param snapshotDate 랭킹 스냅샷 기준일 (KST 00:00 갱신일)
 * @param entries      상위 랭킹 항목 목록
 * @param myEntry      현재 로그인 사용자의 랭킹 항목 (비로그인 또는 미집계 시 null)
 * @since 2026-04-23
 */
public record CumulativeRankingResponse(
        LocalDate snapshotDate,
        List<Entry> entries,
        Entry myEntry
) {

    /**
     * 개별 랭킹 항목.
     *
     * @param userId   사용자 ID
     * @param nickname 닉네임
     * @param profileImageUrl 프로필 이미지 URL 또는 data URL
     * @param rank     순위
     * @param points   포인트
     * @since 2026-04-23
     */
    public record Entry(UUID userId, String nickname, String profileImageUrl, Integer rank, Integer points) {
    }
}
