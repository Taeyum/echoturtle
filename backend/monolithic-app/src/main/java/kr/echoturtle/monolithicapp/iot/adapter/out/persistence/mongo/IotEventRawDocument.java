package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotDeviceType;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.IotTopicChannel;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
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
 * <p>하드웨어팀 5채널(robots/status, robots/events, robots/errors, bins/status, bins/events) 의
 * 모든 envelope 을 단일 컬렉션에 흡수한다. {@code eventType} discriminator 로 채널을 구분한다.</p>
 * <p>TTL 14일 — MongoDB TTL index 설정은 애플리케이션 시작 시 {@link IotMongoCollectionInitializer}
 * 에서 검증한다.</p>
 * <p>{@code _id = UUIDv7} 를 PK 로 사용한다.</p>
 *
 * <p>레거시 of* 정적 팩토리(ofSensor/ofPose/ofStatus/ofAck) 와 EventType 4종(SENSOR/POSE/STATUS/ACK)
 * 은 후속 도메인 단계에서 다시 사용할 가능성이 있어 그대로 보존한다. 파일럿 단계의 호출 경로는
 * {@link #ofEnvelope} 하나로 단일화되어 있다.</p>
 *
 * @since 2026-05
 */
@Getter
@Document(collection = "iot_event_raw")
public class IotEventRawDocument {

    /**
     * 이벤트 원본 토픽 유형 식별자.
     *
     * <p>ROBOT_xxx, BIN_xxx 는 하드웨어팀 5채널(eco-turtle/{type}/+/{channel}) 직접 매핑.
     * SENSOR, POSE, STATUS, ACK 는 레거시 turtle/+/{purpose}/in 기반으로 후속 도메인 단계에서
     * 다시 활용 예정.</p>
     */
    public enum EventType {
        ROBOT_STATUS,
        ROBOT_EVENTS,
        ROBOT_ERRORS,
        BIN_STATUS,
        BIN_EVENTS,
        SENSOR,
        POSE,
        STATUS,
        ACK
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
     * 하드웨어팀 envelope 을 그대로 적재하는 도큐먼트를 생성한다.
     *
     * <p>{@link EventType} 은 토픽의 {@code device_type} + {@code channel} 조합으로 결정된다
     * (예: robots + events → {@code ROBOT_EVENTS}, bins + status → {@code BIN_STATUS}).</p>
     * <p>{@code observed_at} 은 envelope 의 {@code timestamp} 를 그대로 사용한다 — 하드웨어 시계
     * 기준이며 timeseries 정렬의 단일 진실원이다.</p>
     * <p>{@code payload} 에는 envelope 전체(message_id/type/timestamp/data) 를 보존하여
     * 후속 도메인 단계가 type 별 재해석을 수행할 수 있게 한다.</p>
     *
     * @param id       서버 측 UUIDv7
     * @param topic    토픽 파싱 결과 (deviceType + channel)
     * @param envelope 하드웨어팀 정의 공통 envelope
     * @return IotEventRawDocument
     * @since 2026-05
     */
    public static IotEventRawDocument ofEnvelope(
            final UUID id,
            final ParsedIotTopic topic,
            final MqttEnvelope envelope
    ) {
        return new IotEventRawDocument(
                id,
                eventTypeFor(topic.deviceType(), topic.channel()),
                topic.deviceId(),
                envelope.timestamp(),
                envelope);
    }

    private static EventType eventTypeFor(final IotDeviceType deviceType, final IotTopicChannel channel) {
        return switch (deviceType) {
            case ROBOTS -> switch (channel) {
                case STATUS -> EventType.ROBOT_STATUS;
                case EVENTS -> EventType.ROBOT_EVENTS;
                case ERRORS -> EventType.ROBOT_ERRORS;
            };
            case BINS -> switch (channel) {
                case STATUS -> EventType.BIN_STATUS;
                case EVENTS -> EventType.BIN_EVENTS;
                case ERRORS -> throw new IllegalArgumentException(
                        "bin errors channel not subscribed yet — topic parser must reject upstream");
            };
        };
    }

    /**
     * sensor 토픽 원본 도큐먼트를 생성한다 (레거시 — 도메인 단계 재활용 예정).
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
     * pose 토픽 원본 도큐먼트를 생성한다 (레거시 — 도메인 단계 재활용 예정).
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
     * status 토픽 원본 도큐먼트를 생성한다 (레거시 — 도메인 단계 재활용 예정).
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
     * ack 토픽 원본 도큐먼트를 생성한다 (레거시 — 도메인 단계 재활용 예정).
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
