package kr.echoturtle.common.event.iot;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 백엔드 → 잿슨 명령 ({@code command} envelope.data.action) 의 9종 가능값.
 *
 * <p>monolithic {@code RobotCommandAction} (hw_api 명세 §5) 와 1:1 wire-format 정합을 유지한다.
 * 각 action 은 envelope.data 안에 필요한 추가 필드({@link #requiredFields()}) 를 명시하며,
 * 발행 전 publisher 가 이 집합을 통해 누락 파라미터를 사전 검증한다.</p>
 *
 * <p>잿슨팀이 인식하지 못하는 action 이름을 전송하면 {@code UNSUPPORTED_ACTION} 오류 응답이
 * {@code command_result} 로 회신되므로, 이 enum 의 이름이 wire-format 그 자체다.</p>
 *
 * @since 2026-05-19
 */
public enum RobotCommandAction {

    /** 자율 배회 시작. */
    START_PATROL(Set.of()),

    /** 현재 동작 정지 후 대기. */
    STOP(Set.of()),

    /** 현재 작업 중단 후 시작 위치로 복귀하고 종료. */
    END_PLOGGING(Set.of()),

    /** 즉시 비상정지 — 어떤 상태에서도 최우선으로 처리된다. */
    EMERGENCY_STOP(Set.of()),

    /** 비상정지 / 일시정지 해제. */
    RESUME(Set.of()),

    /** 지정 지점으로 복귀. */
    RETURN_TO_POINT(Set.of()),

    /** 수동조종 모드 진입. */
    SET_MODE_MANUAL(Set.of()),

    /** 자율 모드 복귀. */
    SET_MODE_AUTO(Set.of()),

    /**
     * 모션·LED·음성 preset 통합 표현 명령.
     *
     * <p>페이로드에 {@code preset_id} 필드가 필수로 포함되어야 한다.
     * whitelist 검증은 잿슨팀이 담당하며, 알 수 없는 preset_id 는
     * {@code command_result} 의 {@code error_code="UNSUPPORTED_PRESET"} 으로 회신된다.</p>
     */
    EXPRESS(Set.of("preset_id"));

    private static final Map<String, RobotCommandAction> BY_NAME =
            Arrays.stream(values())
                    .collect(Collectors.toUnmodifiableMap(Enum::name, Function.identity()));

    private final Set<String> requiredFields;

    RobotCommandAction(final Set<String> requiredFields) {
        this.requiredFields = requiredFields;
    }

    /**
     * envelope.data 안에 반드시 존재해야 하는 키 집합을 반환한다.
     *
     * <p>반환 집합은 {@link Set#of(Object[])} 로 생성된 불변 집합이다.
     * 필수 필드가 없는 action 은 빈 집합을 반환한다.</p>
     *
     * @return 필수 필드 이름 불변 집합 (없으면 빈 집합)
     * @since 2026-05-19
     */
    public Set<String> requiredFields() {
        return this.requiredFields;
    }

    /**
     * 명세 이름(대문자 SNAKE_CASE) 으로 enum 을 조회한다.
     *
     * <p>입력값이 {@code null} 이거나 공백만 포함한 경우, 또는 정의되지 않은 값이면
     * {@link Optional#empty()} 를 반환하고 예외를 던지지 않는다.</p>
     *
     * @param name 조회할 열거형 이름 문자열
     * @return 매칭되는 열거형 값을 감싼 {@link Optional}, 없으면 {@link Optional#empty()}
     * @since 2026-05-19
     */
    public static Optional<RobotCommandAction> from(final String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_NAME.get(name));
    }
}
