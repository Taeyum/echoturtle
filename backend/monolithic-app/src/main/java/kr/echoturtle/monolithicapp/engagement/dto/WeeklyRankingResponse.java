package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 주간 랭킹 응답 DTO.
 *
 * <p>{@code displayName}은 UserService.findById 배치 조회로 N+1을 방지한다.</p>
 *
 * @param weekStart 주간 시작일 (월요일)
 * @param entries   랭킹 항목 목록
 * @since 2026-04-23
 */
public record WeeklyRankingResponse(
        LocalDate weekStart,
        List<Entry> entries
) {

    /**
     * 개별 랭킹 항목.
     *
     * @param userId      사용자 ID
     * @param displayName 표시 이름
     * @param rank        순위
     * @param points      포인트
     * @since 2026-04-23
     */
    public record Entry(UUID userId, String displayName, Integer rank, Integer points) {
    }
}
