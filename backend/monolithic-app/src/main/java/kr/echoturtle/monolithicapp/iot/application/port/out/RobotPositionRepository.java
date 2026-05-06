package kr.echoturtle.monolithicapp.iot.application.port.out;

import kr.echoturtle.monolithicapp.iot.domain.RobotPosition;

/**
 * 로봇 위치 저장 Port.
 *
 * @since 2026-05
 */
public interface RobotPositionRepository {

    /**
     * 로봇 위치 상태를 UPSERT 한다 (device_id 기준 최신 1행 유지).
     *
     * @param robotPosition 저장할 로봇 위치 도메인 엔티티
     * @since 2026-05
     */
    void upsert(RobotPosition robotPosition);
}
