package kr.echoturtle.common.event.iot;

import java.util.List;
import java.util.Optional;

/**
 * 로봇에게 전달하는 명령 동작 유형을 정의하는 열거형.
 *
 * <p>각 명령마다 MQTT 페이로드에 반드시 포함되어야 하는 필드 목록({@link #requiredFields()})을
 * 보유한다. publisher 가 페이로드를 구성하기 전 {@code requiredFields()} 를 조회하여
 * 누락 여부를 사전 검증할 수 있다.</p>
 *
 * <p>monolithic 커밋 {@code 2bec9ca3} 과 정합을 유지한다.
 * {@code CLEAN_TRASH} 는 해당 커밋에서 제거되었으므로 본 열거형에 포함되지 않는다.</p>
 *
 * @since 2026-05-18
 */
public enum RobotCommandAction {

    /**
     * 로봇 자율 주행을 시작한다.
     */
    START(List.of()),

    /**
     * 로봇 동작을 완전히 중단한다.
     */
    STOP(List.of()),

    /**
     * 로봇 동작을 일시 정지한다.
     */
    PAUSE(List.of()),

    /**
     * 일시 정지된 로봇 동작을 재개한다.
     */
    RESUME(List.of()),

    /**
     * 로봇을 홈 베이스로 복귀시킨다.
     */
    RETURN_HOME(List.of()),

    /**
     * 로봇을 즉시 비상 정지시킨다.
     *
     * <p>어떤 상태에서도 최우선으로 처리된다.</p>
     */
    EMERGENCY_STOP(List.of()),

    /**
     * 로봇의 운행 모드를 변경한다.
     *
     * <p>페이로드에 {@code mode} 필드가 필수로 포함되어야 한다.</p>
     */
    SET_MODE(List.of("mode")),

    /**
     * 로봇을 지정한 좌표로 이동시킨다.
     *
     * <p>페이로드에 {@code latitude}(위도) 와 {@code longitude}(경도) 필드가
     * 필수로 포함되어야 한다.</p>
     */
    MOVE_TO(List.of("latitude", "longitude")),

    /**
     * 로봇 스피커를 통해 텍스트를 음성으로 출력한다.
     *
     * <p>페이로드에 {@code text} 필드가 필수로 포함되어야 한다.</p>
     */
    SPEAK(List.of("text")),

    /**
     * 로봇 시스템을 종료한다.
     */
    SHUTDOWN(List.of());

    private final List<String> requiredFields;

    RobotCommandAction(final List<String> requiredFields) {
        this.requiredFields = requiredFields;
    }

    /**
     * 이 명령을 수행하기 위해 MQTT 페이로드에 반드시 포함되어야 하는 필드 이름 목록을 반환한다.
     *
     * <p>반환 리스트는 {@link List#of(Object[])} 로 생성된 불변 리스트다.
     * 수정 시 {@link UnsupportedOperationException} 이 발생한다.</p>
     *
     * @return 필수 필드 이름 불변 리스트 (필수 필드가 없으면 빈 리스트)
     */
    public List<String> requiredFields() {
        return this.requiredFields;
    }

    /**
     * 문자열 값으로 {@code RobotCommandAction} 을 조회한다.
     *
     * <p>입력값이 {@code null} 이거나 공백만 포함한 경우, 또는 정의되지 않은 값이면
     * {@link Optional#empty()} 를 반환하고 예외를 던지지 않는다.</p>
     *
     * @param value 조회할 열거형 이름 문자열
     * @return 매칭되는 열거형 값을 감싼 {@link Optional},
     *         값이 없으면 {@link Optional#empty()}
     * @since 2026-05-18
     */
    public static Optional<RobotCommandAction> from(final String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(RobotCommandAction.valueOf(value));
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
