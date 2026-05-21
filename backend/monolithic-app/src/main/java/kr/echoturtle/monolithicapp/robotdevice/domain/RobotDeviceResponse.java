package kr.echoturtle.monolithicapp.robotdevice.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 로봇 디바이스 활성 위치 조회 응답 레코드.
 *
 * <p>도메인 계층에 위치하여 {@link RobotDevice} 엔티티 및 {@link RobotDeviceStatus}를
 * 직접 참조한다. 애플리케이션·API 계층은 본 레코드를 통해 도메인 데이터를 수신한다.</p>
 * <p>{@code lastReportAt}은 DB {@code updated_at} 컬럼 값에 해당한다.</p>
 *
 * @param robotId       로봇 디바이스 UUID
 * @param robotCode     로봇 식별 코드 (예: TURTLE-001)
 * @param name          로봇 표시명
 * @param status        현재 운영 상태
 * @param batteryPercent 배터리 잔량 (0~100)
 * @param location      현재 위치 (위도/경도)
 * @param currentRaidId 현재 수행 중인 레이드 ID (없으면 null)
 * @param lastReportAt  마지막 상태 갱신 시각 (DB updated_at)
 * @since 2026-04-23
 */
public record RobotDeviceResponse(
        UUID robotId,
        String robotCode,
        String name,
        RobotDeviceStatus status,
        Integer batteryPercent,
        Location location,
        UUID currentRaidId,
        OffsetDateTime lastReportAt
) {

    /**
     * 로봇 디바이스의 위치 좌표 DTO.
     *
     * @param latitude  위도 (WGS84)
     * @param longitude 경도 (WGS84)
     * @since 2026-04-26
     */
    public record Location(double latitude, double longitude) {
    }

    /**
     * {@link RobotDevice} 엔티티로부터 응답 레코드를 생성한다.
     *
     * @param entity 변환 대상 엔티티
     * @return 응답 레코드
     */
    public static RobotDeviceResponse from(final RobotDevice entity) {
        final Location location = (entity.getLocationLat() != null && entity.getLocationLng() != null)
                ? new Location(entity.getLocationLat(), entity.getLocationLng())
                : null;
        return new RobotDeviceResponse(
                entity.getId(),
                entity.getRobotCode(),
                entity.getName(),
                entity.getStatus(),
                entity.getBatteryPercent(),
                location,
                entity.getCurrentRaidId(),
                entity.getUpdatedAt()
        );
    }
}
