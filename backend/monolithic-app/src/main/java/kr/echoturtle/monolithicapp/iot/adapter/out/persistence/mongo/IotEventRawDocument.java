package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * IoT 이벤트 원본 MongoDB Time Series Document.
 *
 * <p>4종 inbound 토픽(sensor/pose/status/ack) 을 단일 컬렉션에 흡수한다.
 * {@code eventType} discriminator 로 토픽을 구분한다.</p>
 * <p>TTL 14일 — MongoDB TTL index 설정은 애플리케이션 시작 시 MongoConfig 에서 처리한다.</p>
 * <p>{@code _id = UUIDv7} 를 PK 로 사용한다.</p>
 *
 * @since 2026-05
 */
@Getter
@Document(collection = "iot_event_raw")
public class IotEventRawDocument {

    /** 이벤트 원본 토픽 유형 식별자 */
    public enum EventType {
        SENSOR, POSE, STATUS, ACK
    }

    @Id
    private final UUID id;

    @Field("event_type")
    private final EventType eventType;

    @Field("device_id")
    @Indexed
    private final String deviceId;

    /** Time Series Collection timeField — 관측 시각 */
    @Field("observed_at")
    private final OffsetDateTime observedAt;

    /** 원본 payload 내용 — 타입별 구분 없이 Object 로 보관 */
    private final Object payload;

    private IotEventRawDocument(
            final UUID id,
            final EventType eventType,
            final String deviceId,
            final OffsetDateTime observedAt,
            final Object payload
    ) {
        this.id = id;
        this.eventType = eventType;
        this.deviceId = deviceId;
        this.observedAt = observedAt;
        this.payload = payload;
    }

    /**
     * sensor 토픽 원본 도큐먼트를 생성한다.
     *
     * @param id       서버 측 UUIDv7
     * @param deviceId 디바이스 식별자
     * @param payload  TrashDetection payload
     * @return IotEventRawDocument
     * @since 2026-05
     */
    public static IotEventRawDocument ofSensor(
            final UUID id,
            final String deviceId,
            final TrashDetectionPayload payload
    ) {
        return new IotEventRawDocument(id, EventType.SENSOR, deviceId, payload.observedAt(), payload);
    }

    /**
     * pose 토픽 원본 도큐먼트를 생성한다.
     *
     * @param id       서버 측 UUIDv7
     * @param deviceId 디바이스 식별자
     * @param payload  RobotPose payload
     * @return IotEventRawDocument
     * @since 2026-05
     */
    public static IotEventRawDocument ofPose(
            final UUID id,
            final String deviceId,
            final RobotPosePayload payload
    ) {
        return new IotEventRawDocument(id, EventType.POSE, deviceId, payload.observedAt(), payload);
    }

    /**
     * status 토픽 원본 도큐먼트를 생성한다.
     *
     * @param id       서버 측 UUIDv7
     * @param deviceId 디바이스 식별자
     * @param payload  RobotStatus payload
     * @return IotEventRawDocument
     * @since 2026-05
     */
    public static IotEventRawDocument ofStatus(
            final UUID id,
            final String deviceId,
            final RobotStatusPayload payload
    ) {
        return new IotEventRawDocument(id, EventType.STATUS, deviceId, payload.observedAt(), payload);
    }

    /**
     * ack 토픽 원본 도큐먼트를 생성한다.
     *
     * @param id       서버 측 UUIDv7
     * @param deviceId 디바이스 식별자
     * @param payload  CommandAck payload
     * @return IotEventRawDocument
     * @since 2026-05
     */
    public static IotEventRawDocument ofAck(
            final UUID id,
            final String deviceId,
            final CommandAckPayload payload
    ) {
        return new IotEventRawDocument(id, EventType.ACK, deviceId, payload.observedAt(), payload);
    }
}
