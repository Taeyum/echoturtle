package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.MqttPayloadContract;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.error.InvalidReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Set;

/**
 * MQTT inbound payload 를 strict 모드로 역직렬화하고 bean validation 을 수행한다.
 *
 * <p>base {@link ObjectMapper} 를 복사하여 {@code FAIL_ON_UNKNOWN_PROPERTIES=true},
 * {@code FAIL_ON_NULL_FOR_PRIMITIVES=true} 를 활성화한 dedicated mapper 를 사용한다.
 * 이를 통해 IoT 스키마 계약 위반을 early-fail 로 거부한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
public class MqttPayloadDecoder {

    private final ObjectMapper strictMapper;
    private final Validator validator;

    /**
     * base ObjectMapper 를 복사하여 strict 설정을 적용하고, validator 를 주입받아 초기화한다.
     *
     * @param baseMapper Spring Boot 자동 구성 ObjectMapper
     * @param validator  jakarta.validation Validator
     */
    public MqttPayloadDecoder(final ObjectMapper baseMapper, final Validator validator) {
        this.strictMapper = baseMapper.copy()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES);
        this.validator = validator;
    }

    /**
     * payload 바이트를 strict 역직렬화하고 bean validation 까지 완료된 객체를 반환한다.
     *
     * @param <T>  대상 타입
     * @param raw  MQTT payload 바이트 배열
     * @param type 역직렬화 대상 클래스
     * @return 검증 완료된 payload 객체
     * @throws InvalidMqttPayloadException 미지원 필드, malformed JSON, 제약 조건 위반 시
     */
    public <T> T decode(final byte[] raw, final Class<T> type) {
        final T parsed;
        try {
            parsed = this.strictMapper.readerFor(type).readValue(raw);
        } catch (UnrecognizedPropertyException ex) {
            throw new InvalidMqttPayloadException(InvalidReason.UNKNOWN_FIELD, ex.getMessage());
        } catch (IOException ex) {
            throw new InvalidMqttPayloadException(InvalidReason.MALFORMED_JSON, ex.getMessage());
        }

        final Set<ConstraintViolation<T>> violations = this.validator.validate(parsed);
        if (!violations.isEmpty()) {
            final ConstraintViolation<T> first = violations.iterator().next();
            throw new InvalidMqttPayloadException(
                    InvalidReason.VALIDATION_FAILED,
                    first.getPropertyPath() + " " + first.getMessage()
            );
        }

        if (parsed instanceof MqttPayloadContract contract) {
            final String violationMessage = contract.contractViolationMessage();
            if (violationMessage != null) {
                throw new InvalidMqttPayloadException(InvalidReason.VALIDATION_FAILED, violationMessage);
            }
        }

        return parsed;
    }
}
