package kr.echoturtle.chatmedia.infrastructure.kafka.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 object storage 삭제 요청 payload.
 *
 * @param photoId     사진 ID
 * @param raidId      레이드 ID
 * @param objectKey   object storage key
 * @param requestedAt 삭제 요청 시각
 * @since 2026-05-13
 */
public record PhotoStorageDeleteRequestedPayload(
        String photoId,
        UUID raidId,
        String objectKey,
        Instant requestedAt
) {
}
