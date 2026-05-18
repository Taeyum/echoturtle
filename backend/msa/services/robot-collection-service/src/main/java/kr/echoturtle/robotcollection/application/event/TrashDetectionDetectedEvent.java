package kr.echoturtle.robotcollection.application.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * mqtt-bridge-service 가 {@code turtle.trash.detected.v1} 토픽에 발행하는
 * 쓰레기 감지 이벤트 페이로드 — consumer 측 역직렬화 전용 record.
 *
 * <p>mqtt-bridge-service 의 {@code TrashDetectionPayload} 와 동일한 와이어 스키마를 따른다.
 * {@code @JsonIgnoreProperties(ignoreUnknown = true)} 로 후방 호환성을 보장한다.
 * mqtt-bridge-service 의 record 를 직접 import 하지 않아 out-of-package 의존성을 회피한다.</p>
 *
 * <p>{@code raidId} 는 MQTT 수신 시점에 null 일 수 있다. robot-collection-service 가
 * {@code RobotDeviceCurrentRaidClient} 를 통해 현재 레이드 ID 를 보강한다.</p>
 *
 * @param trashId          IoT 기기 로컬 쓰레기 식별자
 * @param deviceId         IoT 기기 식별자 (device serial)
 * @param classId          검출 클래스 번호
 * @param className        검출 클래스 명칭
 * @param detectionStatus  검출 상태 문자열 (DETECTED / TRACKED / LOST)
 * @param observedAt       센서 관측 일시 (UTC)
 * @param raidId           레이드 ID. MQTT 브리지 시점 null 가능
 * @param position         3D 위치 좌표
 * @param positionFrameId  위치 기준 좌표계 프레임 ID (nullable, 기본값 "map")
 * @param size             3D 바운딩 박스 크기 (nullable)
 * @param confidence       신뢰도 (0.0~1.0)
 * @param imageUrl         캡처 이미지 URL (nullable)
 * @since 2026-05-17
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrashDetectionDetectedEvent(
        String trashId,
        String deviceId,
        int classId,
        String className,
        String detectionStatus,
        OffsetDateTime observedAt,
        UUID raidId,
        Position position,
        String positionFrameId,
        Size size,
        double confidence,
        String imageUrl
) {

    /**
     * 3D 공간 좌표 record.
     *
     * @param x X 좌표 (미터)
     * @param y Y 좌표 (미터)
     * @param z Z 좌표 (미터)
     * @since 2026-05-17
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Position(double x, double y, double z) {
    }

    /**
     * 3D 바운딩 박스 크기 record. nullable 필드를 허용하기 위해 {@link Double} wrapper 를 사용한다.
     *
     * <p>필드명 {@code dx/dy/dz} 는 wire {@code SizePayload.dx/dy/dz} 와 정합된다.</p>
     *
     * @param dx 가로 (미터), null 허용
     * @param dy 세로 (미터), null 허용
     * @param dz 깊이 (미터), null 허용
     * @since 2026-05-17
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Size(Double dx, Double dy, Double dz) {
    }
}
