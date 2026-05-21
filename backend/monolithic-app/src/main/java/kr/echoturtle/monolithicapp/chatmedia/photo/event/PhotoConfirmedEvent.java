package kr.echoturtle.monolithicapp.chatmedia.photo.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 사진 업로드 확정 이벤트.
 *
 * <p>Mongo Photo.confirmed=true 저장 완료 후 발행된다.
 * 리스너(TurtleStatsListener 등)는 포인트 +30 지급 등 후속 처리를 담당한다.
 * 모든 리스너는 동일 {@code photoId} 중복 수신에 대해 idempotent하게 구현해야 한다.</p>
 *
 * @param photoId     확정된 사진 ID (UUIDv7 문자열)
 * @param raidId      사진이 속한 레이드 ID
 * @param uploaderId  업로더 사용자 ID
 * @param objectKey   S3 객체 키
 * @param confirmedAt 확정 일시
 * @since 2026-04-23
 */
public record PhotoConfirmedEvent(
        String photoId,
        UUID raidId,
        UUID uploaderId,
        String objectKey,
        Instant confirmedAt
) {
}
