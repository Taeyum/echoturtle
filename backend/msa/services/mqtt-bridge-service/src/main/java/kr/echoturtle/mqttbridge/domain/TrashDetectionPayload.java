package kr.echoturtle.mqttbridge.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 쓰레기 감지 이벤트 페이로드 wire schema.
 *
 * <p>MQTT {@code robot/{deviceId}/trash} 토픽으로 수신한 JSON 을 역직렬화하여
 * CloudEvents envelope 의 data 필드로 {@code turtle.trash.detected.v1} Kafka 토픽에 발행한다.</p>
 *
 * <p>중첩 record {@link Position} 과 {@link Size} 는 별도 역직렬화 대상이므로
 * JSON 필드명이 snake_case 인 경우 ObjectMapper {@code PropertyNamingStrategies.SNAKE_CASE} 또는
 * {@code @JsonProperty} 를 통해 매핑한다.</p>
 *
 * @param trashId          감지된 쓰레기 고유 식별자 (서버 측 부여 또는 디바이스 임시 ID)
 * @param deviceId         감지를 수행한 로봇(디바이스) 식별자
 * @param classId          쓰레기 분류 클래스 ID (모델 클래스 인덱스)
 * @param className        쓰레기 분류 클래스명 (예: "plastic_bottle", "can")
 * @param detectionStatus  감지 상태 (DETECTED / TRACKED / LOST)
 * @param observedAt       로봇 현지에서 감지한 시각 (UTC OffsetDateTime)
 * @param raidId           연관된 레이드 식별자 (없으면 {@code null})
 * @param position         3차원 공간 위치 ({@link Position})
 * @param positionFrameId  위치 기준 좌표계 프레임 ID (nullable, 기본값 "map")
 * @param size             감지 객체의 3차원 크기 ({@link Size})
 * @param confidence       모델 신뢰도 (0.0 ~ 1.0)
 * @param imageUrl         감지 당시 캡처 이미지 URL (없으면 {@code null})
 * @since 2026-05-17
 */
public record TrashDetectionPayload(
        String trashId,
        String deviceId,
        Integer classId,
        String className,
        String detectionStatus,
        OffsetDateTime observedAt,
        UUID raidId,
        Position position,
        String positionFrameId,
        Size size,
        Double confidence,
        String imageUrl
) {

    /**
     * 감지 객체의 3차원 공간 위치.
     *
     * @param x X축 좌표 (단위: 미터, 로봇 좌표계 기준)
     * @param y Y축 좌표 (단위: 미터, 로봇 좌표계 기준)
     * @param z Z축 좌표 (단위: 미터, 로봇 좌표계 기준)
     */
    public record Position(Double x, Double y, Double z) {}

    /**
     * 감지 객체의 3차원 크기.
     *
     * <p>필드명 {@code dx/dy/dz} 는 wire {@code SizePayload.dx/dy/dz} 와 정합된다.</p>
     *
     * @param dx 가로 (단위: 미터)
     * @param dy 세로 (단위: 미터)
     * @param dz 깊이 (단위: 미터)
     */
    public record Size(Double dx, Double dy, Double dz) {}
}
