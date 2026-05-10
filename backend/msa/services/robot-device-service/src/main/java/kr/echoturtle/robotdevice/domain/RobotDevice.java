package kr.echoturtle.robotdevice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import kr.echoturtle.common.domain.BaseEntity;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

/**
 * 로봇 디바이스 도메인 Aggregate Root.
 *
 * <p>DB 테이블: {@code robot_device.robot_device}.</p>
 * <p>UUIDv7 PK는 애플리케이션 레이어({@link kr.echoturtle.common.domain.UuidV7Generator})에서 발급한다.</p>
 * <p>{@link BaseEntity}로부터 {@code created_at}, {@code updated_at} 감사 필드를 상속한다.</p>
 * <p>크로스 도메인 JPA 연관관계 없이 {@code current_raid_id}를 opaque UUID로 보관한다.</p>
 *
 * @since 2026-05-10
 */
@Getter
@NoArgsConstructor(access = PROTECTED)
@Entity
@Table(name = "robot_device", schema = "robot_device")
public class RobotDevice extends BaseEntity {

    /**
     * UUIDv7 기반 기본 키.
     */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /**
     * 로봇 식별 코드 — 운영 코드로 사람이 읽기 쉬운 고유 값 (예: TURTLE-001).
     * 변경 불가 (UNIQUE 제약).
     */
    @Column(name = "robot_code", nullable = false, unique = true, length = 40, updatable = false)
    private String robotCode;

    /**
     * 하드웨어 시리얼 번호 — 제조사 부여 고유 식별자.
     * 변경 불가 (UNIQUE 제약).
     */
    @Column(name = "serial_number", nullable = false, unique = true, length = 64, updatable = false)
    private String serialNumber;

    /**
     * 로봇 디바이스 표시명.
     */
    @Column(name = "name", nullable = false, length = 80)
    private String name;

    /**
     * 현재 운영 상태.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RobotDeviceStatus status;

    /**
     * 배터리 잔량 (0~100, 퍼센트).
     */
    @Column(name = "battery_percent")
    private Integer batteryPercent;

    /**
     * 현재 위치의 위도 (WGS84).
     */
    @Column(name = "location_lat")
    private Double locationLat;

    /**
     * 현재 위치의 경도 (WGS84).
     */
    @Column(name = "location_lng")
    private Double locationLng;

    /**
     * 현재 수행 중인 레이드 ID (nullable).
     * 작업 없이 대기 중이면 null.
     * 크로스 도메인 JPA 연관관계 없이 UUID만 보관한다.
     */
    @Column(name = "current_raid_id")
    private UUID currentRaidId;

    /**
     * 새 로봇 디바이스 Aggregate를 생성한다.
     *
     * @param id            UUIDv7 기본 키
     * @param robotCode     로봇 식별 코드
     * @param serialNumber  하드웨어 시리얼 번호
     * @param name          표시명
     * @param status        초기 운영 상태
     * @param batteryPercent 배터리 잔량 (nullable)
     * @param locationLat   초기 위도 (nullable)
     * @param locationLng   초기 경도 (nullable)
     * @param currentRaidId 현재 레이드 ID (nullable)
     */
    @Builder
    private RobotDevice(
            final UUID id,
            final String robotCode,
            final String serialNumber,
            final String name,
            final RobotDeviceStatus status,
            final Integer batteryPercent,
            final Double locationLat,
            final Double locationLng,
            final UUID currentRaidId
    ) {
        this.id = id;
        this.robotCode = robotCode;
        this.serialNumber = serialNumber;
        this.name = name;
        this.status = status;
        this.batteryPercent = batteryPercent;
        this.locationLat = locationLat;
        this.locationLng = locationLng;
        this.currentRaidId = currentRaidId;
    }

    /**
     * 로봇 상태를 변경한다.
     *
     * @param newStatus 변경할 운영 상태
     */
    public void changeStatus(final RobotDeviceStatus newStatus) {
        this.status = newStatus;
    }

    /**
     * 현재 위치 정보와 배터리 잔량을 갱신한다.
     *
     * @param lat            새 위도
     * @param lng            새 경도
     * @param batteryPercent 새 배터리 잔량 (nullable)
     */
    public void updateTelemetry(final double lat, final double lng, final Integer batteryPercent) {
        this.locationLat = lat;
        this.locationLng = lng;
        this.batteryPercent = batteryPercent;
    }

    /**
     * 레이드 배정 정보를 갱신한다.
     *
     * @param raidId 새로 배정된 레이드 ID (null이면 배정 해제)
     */
    public void assignRaid(final UUID raidId) {
        this.currentRaidId = raidId;
    }
}
