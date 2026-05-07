package kr.echoturtle.monolithicapp.iot.application.event.recorded;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 명령 ACK PG 저장 완료 이벤트 — ReceiveCommandAckService 가 DB commit 직후 발행한다.
 *
 * <p>downstream consumer 는 {@code @TransactionalEventListener(AFTER_COMMIT)} 으로 소비해야 한다.
 * {@code commandId} 기준 dedup 이 보장된 이후 발행되므로 중복 이벤트가 발생하지 않는다.</p>
 *
 * @param ackId      PG 에 저장된 ACK UUIDv7 식별자
 * @param commandId  서버가 발행한 명령 식별자 (dedup key)
 * @param deviceId   IoT 디바이스 식별자
 * @param result     응답 결과 ("ACK", "NACK", "TIMEOUT")
 * @param observedAt IoT 디바이스 응답 시각
 * @since 2026-05
 */
public record RobotCommandAckRecordedEvent(
        UUID ackId,
        UUID commandId,
        String deviceId,
        String result,
        OffsetDateTime observedAt
) {
}
