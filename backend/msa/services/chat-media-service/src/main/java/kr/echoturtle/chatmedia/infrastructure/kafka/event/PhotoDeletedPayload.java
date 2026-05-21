package kr.echoturtle.chatmedia.infrastructure.kafka.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 soft delete 이벤트 payload.
 *
 * @param photoId    사진 ID
 * @param raidId     레이드 ID
 * @param uploaderId 업로더 ID
 * @param deletedBy  삭제 요청자 ID
 * @param deletedAt  삭제 요청 시각
 * @since 2026-05-13
 */
public record PhotoDeletedPayload(
        String photoId,
        UUID raidId,
        UUID uploaderId,
        UUID deletedBy,
        Instant deletedAt
) {
}
