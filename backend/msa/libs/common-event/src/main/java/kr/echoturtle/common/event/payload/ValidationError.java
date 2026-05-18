package kr.echoturtle.common.event.payload;

/**
 * MQTT payload 검증 실패 분류 열거형.
 *
 * <p>Bean Validation 으로 표현하기 어려운 시맨틱 위반을 구조화된 타입으로 정의한다.
 * {@link TrashDetectionValidationResult.Failure} 의 원인 코드로 사용된다.</p>
 *
 * @since 2026-05-17
 */
public enum ValidationError {

    /**
     * {@code class_id} 와 {@code class_name} 이 서로 일치하지 않는 경우.
     *
     * <p>class_name 이 blank 이거나, {@link TrashClass#wireName()} 과 다른 값인 경우,
     * 또는 지원하지 않는 class_id 인 경우에 해당한다.</p>
     */
    CLASS_ID_NAME_MISMATCH,

    /**
     * JSON 형식 오류 — 역직렬화 자체가 실패한 경우.
     *
     * <p>필수 필드 누락, 타입 불일치 등 Jackson ObjectMapper 가 예외를 발생시키는 경우이다.</p>
     */
    JSON_FORMAT_ERROR,

    /**
     * Bean Validation 제약 위반 — {@code @NotBlank}, {@code @Min}, {@code @DecimalMax} 등.
     *
     * <p>역직렬화는 성공했으나 Jakarta Validation 통과 실패인 경우이다.</p>
     */
    CONSTRAINT_VIOLATION
}
