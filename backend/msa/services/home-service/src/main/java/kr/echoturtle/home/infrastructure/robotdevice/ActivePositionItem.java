package kr.echoturtle.home.infrastructure.robotdevice;

import java.util.UUID;

/**
 * robot-device-service {@code GET /api/v1/robot-devices/active-positions} 응답의 로봇 단건 항목 DTO.
 *
 * <p>robot-device-service 의 {@code RobotDeviceResponse} contract 를 home-service 에서 필요한 필드만 수신한다.</p>
 *
 * @param robotId   로봇 UUID
 * @param robotCode 로봇 식별 코드 (예: TURTLE-001)
 * @param name      로봇 표시명
 * @param location  현재 위치 좌표 (없으면 null)
 * @since 2026-05-18
 */
public record ActivePositionItem(
        UUID robotId,
        String robotCode,
        String name,
        Location location
) {

    /**
     * 로봇 디바이스의 위치 좌표.
     *
     * @param latitude  위도 (WGS84)
     * @param longitude 경도 (WGS84)
     * @since 2026-05-18
     */
    public record Location(double latitude, double longitude) {
    }
}
