package kr.echoturtle.home.infrastructure.robotdevice;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * robot-device-service {@code GET /api/v1/robot-devices/active-positions} 응답 DTO.
 *
 * <p>robot-device-service 의 {@code RobotDeviceListResponse} contract 를 공유한다.
 * {@code generatedAt} 필드명은 robot-device-service 응답 contract 와 동일하다.</p>
 *
 * @param robots      활성 로봇 디바이스 목록
 * @param generatedAt 응답 생성 시각
 * @since 2026-05-18
 */
public record ActivePositionsResponse(
        List<ActivePositionItem> robots,
        OffsetDateTime generatedAt
) {
}
