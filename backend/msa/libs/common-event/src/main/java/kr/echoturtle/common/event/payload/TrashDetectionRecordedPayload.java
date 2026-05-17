package kr.echoturtle.common.event.payload;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * {@code turtle.trash.detection.recorded.v1} 토픽 Kafka 페이로드 record.
 *
 * <p>robot-collection-service 가 TrashDetection PG INSERT 완료 후 afterCommit 에서 발행한다.
 * raw event 13 필드 + {@code detectionId} (PG PK) + {@code receivedAt} + {@code positionFrameId}
 * + {@code sizeDx}/{@code sizeDy}/{@code sizeDz} = 17 필드로 구성된다.</p>
 *
 * <p><b>skip 정책 사후 보장</b>: publisher 까지 도달하는 페이로드는 {@code raidId} 가 non-null 이다.
 * raidId null (fail-closed) 또는 detectionStatus=LOST 인 경우 publisher 에서 skip 되므로
 * consumer 는 raidId non-null 을 가정할 수 있다.</p>
 *
 * <p>{@code @JsonIgnoreProperties(ignoreUnknown = true)} 로 consumer 측 후방 호환성을 보장한다.</p>
 *
 * @param detectionId      PG {@code robot_collection.trash_detection.id} (UUIDv4 PK)
 * @param trashId          IoT 기기 로컬 쓰레기 식별자
 * @param deviceId         IoT 기기 식별자 (device serial)
 * @param raidId           레이드 ID (non-null 보장 — skip 정책 적용 후 도달)
 * @param classId          검출 클래스 번호
 * @param className        검출 클래스 명칭
 * @param detectionStatus  검출 상태 문자열 (DETECTED / TRACKED — LOST 는 skip 대상)
 * @param observedAt       센서 관측 일시 (UTC)
 * @param receivedAt       서버 수신 일시 (UTC)
 * @param position         3D 위치 좌표
 * @param positionFrameId  위치 기준 좌표계 프레임 ID (기본값 "map")
 * @param size             3D 바운딩 박스 크기 (nullable, 후방 호환용)
 * @param sizeDx           바운딩 박스 가로 (미터, nullable)
 * @param sizeDy           바운딩 박스 세로 (미터, nullable)
 * @param sizeDz           바운딩 박스 깊이 (미터, nullable)
 * @param confidence       신뢰도 (0.0~1.0)
 * @param imageUrl         캡처 이미지 URL (nullable)
 * @since 2026-05-17
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrashDetectionRecordedPayload(
        UUID detectionId,
        String trashId,
        String deviceId,
        UUID raidId,
        int classId,
        String className,
        String detectionStatus,
        OffsetDateTime observedAt,
        OffsetDateTime receivedAt,
        Position position,
        String positionFrameId,
        Size size,
        Double sizeDx,
        Double sizeDy,
        Double sizeDz,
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
    public record Position(double x, double y, double z) {
    }

    /**
     * 3D 바운딩 박스 크기 record. nullable 필드를 허용하기 위해 {@link Double} wrapper 를 사용한다.
     *
     * <p>후방 호환 목적으로 유지되는 nested record 이다. 신규 consumer 는 최상위 {@code sizeDx/sizeDy/sizeDz}
     * flat 필드를 우선 사용한다.</p>
     *
     * @param dx 가로 (미터), null 허용
     * @param dy 세로 (미터), null 허용
     * @param dz 깊이 (미터), null 허용
     * @since 2026-05-17
     */
    public record Size(Double dx, Double dy, Double dz) {
    }
}
