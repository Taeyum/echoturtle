package kr.echoturtle.monolithicapp.iot.application.port.out;

import kr.echoturtle.monolithicapp.iot.domain.RobotStatus;

/**
 * 로봇 상태 저장 Port.
 *
 * @since 2026-05
 */
public interface RobotStatusRepository {

    /**
     * 로봇 운영 상태를 UPSERT 한다 (device_id 기준 최신 1행 유지).
     *
     * @param robotStatus 저장할 로봇 상태 도메인 엔티티
     * @since 2026-05
     */
    void upsert(RobotStatus robotStatus);
}
