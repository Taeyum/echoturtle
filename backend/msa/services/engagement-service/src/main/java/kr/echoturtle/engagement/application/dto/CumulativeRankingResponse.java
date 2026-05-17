package kr.echoturtle.engagement.application.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 누적 랭킹 응답 DTO.
 *
 * <p>nickname 은 user-service 배치 조회로 채운다. user-service 응답 불능 시 null 반환.</p>
 * <p>profileImageUrl 은 user-service 가 현재 미제공하므로 항상 null.</p>
 *
 * @param snapshotDate 랭킹 스냅샷 기준일 (KST 00:00 갱신일)
 * @param entries      상위 랭킹 항목 목록
 * @param myEntry      현재 로그인 사용자의 랭킹 항목 (비로그인 또는 미집계 시 null)
 * @since 2026-05-18
 */
public record CumulativeRankingResponse(
        LocalDate snapshotDate,
        List<Entry> entries,
        Entry myEntry
) {

    /**
     * 개별 랭킹 항목.
     *
     * @param userId          사용자 ID
     * @param nickname        닉네임 (user-service 조회 실패 시 null)
     * @param profileImageUrl 프로필 이미지 URL (현재 미제공, 항상 null)
     * @param rank            순위
     * @param points          포인트
     * @since 2026-05-18
     */
    public record Entry(
            UUID userId,
            String nickname,
            String profileImageUrl,
            Integer rank,
            Integer points
    ) {}
}
