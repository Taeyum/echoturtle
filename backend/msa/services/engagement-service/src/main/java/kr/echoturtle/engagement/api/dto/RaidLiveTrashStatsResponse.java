package kr.echoturtle.engagement.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 실시간 쓰레기 통계 API 응답.
 *
 * <p>monolithic-app {@code RaidLiveTrashStatsResponse} 와 동일한 필드 구조를 유지한다.</p>
 *
 * @param raidId           레이드 ID
 * @param totalCount       LOST 제외 총 검출 건수
 * @param collectionByType 클래스별 검출 건수 목록
 * @param updatedAt        서버 응답 시각
 * @since 2026-05-18
 */
public record RaidLiveTrashStatsResponse(
        UUID raidId,
        long totalCount,
        List<TrashTypeCount> collectionByType,
        OffsetDateTime updatedAt
) {

    /**
     * 클래스별 검출 건수 항목.
     *
     * @param classId   IoT vision 클래스 번호
     * @param className IoT vision 클래스 식별명
     * @param count     검출 건수 (LOST 제외)
     * @since 2026-05-18
     */
    public record TrashTypeCount(
            int classId,
            String className,
            long count
    ) {
    }
}
