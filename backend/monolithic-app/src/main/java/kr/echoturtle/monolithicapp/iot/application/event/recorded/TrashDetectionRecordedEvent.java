package kr.echoturtle.monolithicapp.iot.application.event.recorded;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 쓰레기 검출 PG 커밋 완료 이벤트 — ReceiveTrashDetectionService 가 DB commit 직후 발행한다.
 *
 * <p>이미 {@code TransactionSynchronization.afterCommit()} 안에서 발행되므로
 * downstream consumer 는 일반 {@code @EventListener} 로 소비한다.
 * DTO 를 포함하지 않으므로 외부 bounded context 로의 의존 전파가 없다.</p>
 *
 * @param detectionId PG 에 저장된 쓰레기 검출 UUIDv7 식별자
 * @param trashId     IoT 디바이스가 발행한 쓰레기 식별자 (dedup key)
 * @param deviceId    IoT 디바이스 식별자
 * @param observedAt  IoT 디바이스 관측 시각
 * @since 2026-05
 */
public record TrashDetectionRecordedEvent(
        UUID detectionId,
        String trashId,
        String deviceId,
        OffsetDateTime observedAt
) {
}
