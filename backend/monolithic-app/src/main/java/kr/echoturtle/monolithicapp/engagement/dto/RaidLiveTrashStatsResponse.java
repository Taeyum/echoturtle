package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Active raid live trash collection stats.
 *
 * @param raidId           raid ID
 * @param totalCount       total detected trash count for the raid
 * @param collectionByType trash counts grouped by vision class
 * @param updatedAt        server response time
 * @since 2026-05
 */
public record RaidLiveTrashStatsResponse(
        UUID raidId,
        long totalCount,
        List<TrashTypeCount> collectionByType,
        OffsetDateTime updatedAt
) {

    /**
     * Trash count per vision class.
     *
     * @param classId   IoT vision model class id
     * @param className IoT vision model class wire name
     * @param label     user-facing Korean label
     * @param count     collected count
     * @since 2026-05
     */
    public record TrashTypeCount(
            int classId,
            String className,
            String label,
            long count
    ) {
    }
}
