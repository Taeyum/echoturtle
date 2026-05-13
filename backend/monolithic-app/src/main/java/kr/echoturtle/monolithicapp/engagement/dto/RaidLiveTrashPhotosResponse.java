package kr.echoturtle.monolithicapp.engagement.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Active raid IoT detection photo response.
 *
 * @param raidId raid ID
 * @param classId IoT vision class id
 * @param label display label
 * @param photos IoT detection photos
 * @since 2026-05
 */
public record RaidLiveTrashPhotosResponse(
        UUID raidId,
        int classId,
        String label,
        List<DetectionPhotoItem> photos
) {
    public record DetectionPhotoItem(
            UUID detectionId,
            int classId,
            String className,
            String label,
            String imageUrl,
            OffsetDateTime observedAt
    ) {
    }
}
