package kr.echoturtle.chatmedia.infrastructure.kafka.event;

import kr.echoturtle.chatmedia.domain.PhotoVisibility;
import kr.echoturtle.chatmedia.domain.TrashType;

import java.time.Instant;
import java.util.UUID;

/**
 * photo.confirmed.v1 Kafka 이벤트 페이로드.
 *
 * <p>ChatMediaEventPublisher 가 outbox 에 INSERT 할 때 사용하는 CloudEvents data 필드 레코드.
 * PollingOutboxRelay 가 afterCommit / polling 으로 실제 Kafka 발행을 수행한다.</p>
 *
 * @param photoId     사진 ID (UUIDv7 문자열)
 * @param raidId      레이드 ID
 * @param uploaderId  업로더 사용자 ID
 * @param objectKey   S3 객체 키
 * @param trashType   쓰레기 종류
 * @param visibility  공개 범위
 * @param confirmedAt 확정 시각 (UTC Instant)
 * @since 2026-05-12
 */
public record PhotoConfirmedPayload(
        String photoId,
        UUID raidId,
        UUID uploaderId,
        String objectKey,
        TrashType trashType,
        PhotoVisibility visibility,
        Instant confirmedAt
) {
}
