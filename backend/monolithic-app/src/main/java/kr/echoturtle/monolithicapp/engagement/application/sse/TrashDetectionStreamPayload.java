package kr.echoturtle.monolithicapp.engagement.application.sse;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 쓰레기 검출 SSE event data.
 *
 * @param raidId          레이드 ID
 * @param detectionId     쓰레기 검출 ID
 * @param classId         쓰레기 class ID
 * @param className       쓰레기 class 이름
 * @param confidence      검출 confidence
 * @param detectionStatus 검출 상태
 * @param observedAt      디바이스 관측 시각
 * @param receivedAt      서버 수신 시각
 * @param imageUrl        검출 사진 URL (백엔드 binary relay 경유, 비공개 S3) — 없으면 null
 * @since 2026-05
 */
public record TrashDetectionStreamPayload(
        UUID raidId,
        UUID detectionId,
        int classId,
        String className,
        double confidence,
        String detectionStatus,
        OffsetDateTime observedAt,
        OffsetDateTime receivedAt,
        String imageUrl
) {
}
