package kr.echoturtle.monolithicapp.iot.application.event.recorded;

import java.time.OffsetDateTime;

/**
 * 로봇 위치 PG UPSERT 완료 이벤트 — ReceiveRobotPoseService 가 DB upsert 직후 발행한다.
 *
 * <p>pose 는 {@code @Async @EventListener} 비동기 처리이므로,
 * 이 이벤트도 async thread 에서 발행된다.
 * downstream consumer 는 최신 위치 상태 갱신 알림 목적으로 소비할 수 있다.</p>
 *
 * @param deviceId   IoT 디바이스 식별자
 * @param observedAt IoT 디바이스 관측 시각
 * @since 2026-05
 */
public record RobotPositionRecordedEvent(
        String deviceId,
        OffsetDateTime observedAt
) {
}
