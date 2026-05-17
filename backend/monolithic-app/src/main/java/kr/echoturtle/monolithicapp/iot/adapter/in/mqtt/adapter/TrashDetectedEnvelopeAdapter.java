package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.adapter;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload.PositionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload.SizePayload;
import kr.echoturtle.monolithicapp.iot.domain.vo.TrashClass;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * 하드웨어팀 명세 envelope → 백엔드 도메인 DTO {@link TrashDetectionPayload} 변환 어댑터.
 *
 * <p>명세 (`hw_api/messages/message_schema.md:6.2`) 와 코드 DTO 가 다른 필드 체계를 사용하므로
 * 이 어댑터가 흡수한다. 핵심 변환:</p>
 * <ul>
 *   <li>envelope.timestamp → payload.observedAt (envelope 레벨 → payload 로 이동)</li>
 *   <li>envelope.robotId → payload.assignedRobot (envelope 레벨 → payload 로 이동)</li>
 *   <li>envelope.data.trash_type (문자열) → payload.classId/className (정수 + canonical wireName)</li>
 *   <li>envelope.data.position {x,y,z} → payload.position {frame_id="map", x, y, z, unit="m"} (디폴트 보강)</li>
 *   <li>status 누락 → "detected" 디폴트</li>
 *   <li>envelope.data.image_url, confidence, trash_id 그대로 통과</li>
 * </ul>
 *
 * <p>변환 실패 시 (필수 필드 누락 / 미지원 trash_type 등) {@link Optional#empty()} 반환 → 도메인 라우팅 skip.
 * 이미 raw 적재({@code iot_event_raw}) 는 dispatcher 가 사전 수행하므로 데이터 손실 없음.</p>
 *
 * <p>미지원 trash_type 처리 정책: skip(empty) — 백엔드 {@link TrashClass} enum 확장 시 자연스럽게 라우팅 활성화됨.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
public class TrashDetectedEnvelopeAdapter {

    /** 명세의 trash_type 문자열 → 코드 TrashClass enum 매핑. alias 흡수. */
    private static final Map<String, TrashClass> TRASH_TYPE_ALIASES = Map.ofEntries(
            Map.entry("CIGARETTE_BUTT", TrashClass.CIGARETTE),
            Map.entry("CIGARETTE", TrashClass.CIGARETTE),
            Map.entry("BOTTLE_CAP", TrashClass.BOTTLE_CAP),
            Map.entry("PLASTIC_BAG", TrashClass.PLASTIC_BAG),
            Map.entry("PAPER", TrashClass.PAPER),
            Map.entry("PET_BOTTLE", TrashClass.PLASTIC_BOTTLE),
            Map.entry("PLASTIC_BOTTLE", TrashClass.PLASTIC_BOTTLE),
            Map.entry("CAN", TrashClass.CAN),
            Map.entry("PLASTIC_CONTAINER", TrashClass.PLASTIC_CONTAINER),
            Map.entry("STYROFOAM", TrashClass.STYROFOAM),
            Map.entry("GLASS_BOTTLE", TrashClass.GLASS_BOTTLE)
    );

    private static final String DEFAULT_FRAME_ID = "map";
    private static final String DEFAULT_POSITION_UNIT = "m";
    private static final String DEFAULT_STATUS = "detected";

    /**
     * envelope 을 {@link TrashDetectionPayload} 로 변환한다. 변환 실패 시 empty.
     *
     * @param envelope MQTT envelope (type 은 호출자가 "trash_detected" 임을 보장)
     * @return 변환된 payload, 또는 필수 필드 누락/미지원 trash_type 시 empty
     * @since 2026-05
     */
    public Optional<TrashDetectionPayload> tryConvert(final MqttEnvelope envelope) {
        try {
            return Optional.of(this.convert(envelope));
        } catch (final InvalidEnvelopeException ex) {
            log.warn("iot.trash_detected.envelope.skip reason={} messageId={}",
                    ex.getMessage(), envelope.messageId());
            return Optional.empty();
        }
    }

    private TrashDetectionPayload convert(final MqttEnvelope envelope) {
        final Map<String, Object> data = envelope.data();
        if (data == null) {
            throw new InvalidEnvelopeException("data is null");
        }

        final String trashId = requireString(data, "trash_id");
        final String trashType = requireString(data, "trash_type");
        final TrashClass trashClass = TRASH_TYPE_ALIASES.get(trashType);
        if (trashClass == null) {
            throw new InvalidEnvelopeException("unsupported trash_type=" + trashType);
        }

        final Double confidence = requireNumber(data, "confidence").doubleValue();
        final PositionPayload position = convertPosition(data);
        final String imageUrl = optionalString(data, "image_url");

        final OffsetDateTime observedAt = envelope.timestamp();
        if (observedAt == null) {
            throw new InvalidEnvelopeException("envelope.timestamp is null");
        }

        return new TrashDetectionPayload(
                trashId,
                trashClass.classId(),
                trashClass.wireName(),
                position,
                /* size */ (SizePayload) null,
                DEFAULT_STATUS,
                /* assignedRobot */ envelope.robotId(),
                observedAt,
                /* timeOffsetMs */ null,
                confidence,
                imageUrl
        );
    }

    private static PositionPayload convertPosition(final Map<String, Object> data) {
        final Object raw = data.get("position");
        if (!(raw instanceof Map<?, ?> map)) {
            throw new InvalidEnvelopeException("position is missing or not an object");
        }
        final Double x = numberOrNull(map.get("x"));
        final Double y = numberOrNull(map.get("y"));
        final Double z = numberOrNull(map.get("z"));
        if (x == null || y == null || z == null) {
            throw new InvalidEnvelopeException("position.x/y/z must be numbers");
        }
        return new PositionPayload(DEFAULT_FRAME_ID, x, y, z, DEFAULT_POSITION_UNIT);
    }

    private static String requireString(final Map<String, Object> data, final String key) {
        final Object v = data.get(key);
        if (v == null || v.toString().isBlank()) {
            throw new InvalidEnvelopeException(key + " is missing or blank");
        }
        return v.toString();
    }

    private static Number requireNumber(final Map<String, Object> data, final String key) {
        final Object v = data.get(key);
        if (!(v instanceof Number n)) {
            throw new InvalidEnvelopeException(key + " is missing or not a number");
        }
        return n;
    }

    private static String optionalString(final Map<String, Object> data, final String key) {
        final Object v = data.get(key);
        return (v == null || v.toString().isBlank()) ? null : v.toString();
    }

    private static Double numberOrNull(final Object v) {
        return v instanceof Number n ? n.doubleValue() : null;
    }

    private static final class InvalidEnvelopeException extends RuntimeException {
        InvalidEnvelopeException(final String message) {
            super(message);
        }
    }
}
