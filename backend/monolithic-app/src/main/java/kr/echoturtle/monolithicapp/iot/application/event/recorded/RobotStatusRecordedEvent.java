package kr.echoturtle.monolithicapp.iot.application.event.recorded;

import java.time.OffsetDateTime;

/**
 * 로봇 상태 PG UPSERT 완료 이벤트 — ReceiveRobotStatusService 가 DB commit 직후 발행한다.
 *
 * <p>downstream consumer 는 {@code @TransactionalEventListener(AFTER_COMMIT)} 으로 소비해야 한다.
 * LWT/DISCONNECTED 상태의 경우 {@code statusOrderedAt} 이 {@code receivedAt} 과 동일하다.</p>
 *
 * @param deviceId        IoT 디바이스 식별자
 * @param robotState      로봇 운영 상태 문자열
 * @param batteryPct      배터리 잔량 0~100 (LWT 시 null 가능)
 * @param observedAt      IoT 디바이스 관측 시각
 * @param receivedAt      서버 수신 시각
 * @param statusOrderedAt 스테일 가드 기준 시각 (정상: observedAt, LWT/DISCONNECTED: receivedAt)
 * @since 2026-05
 */
public record RobotStatusRecordedEvent(
        String deviceId,
        String robotState,
        Integer batteryPct,
        OffsetDateTime observedAt,
        OffsetDateTime receivedAt,
        OffsetDateTime statusOrderedAt
) {
}
