package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.error;

/**
 * MQTT payload 검증 실패 사유를 분류한다.
 *
 * <p>메트릭 레이블 및 로그 구조화에 활용된다.</p>
 *
 * @since 2026-05
 */
public enum InvalidReason {

    /** JSON 파싱 자체가 불가능한 malformed 입력. */
    MALFORMED_JSON,

    /** 스키마에 정의되지 않은 필드가 포함된 입력. */
    UNKNOWN_FIELD,

    /** jakarta.validation 제약 조건 위반. */
    VALIDATION_FAILED,

    /** MQTT topic deviceId 와 payload 내부 deviceId 불일치. */
    DEVICE_ID_MISMATCH,

    /** payload 스키마 버전이 지원 범위 밖. */
    SCHEMA_VERSION_MISMATCH
}
