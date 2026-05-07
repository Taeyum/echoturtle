package kr.echoturtle.monolithicapp.iot.domain.vo;

/**
 * 로봇 운영 상태 enum — RobotStatus state 필드에 대응한다.
 *
 * <ul>
 *   <li>{@code IDLE} — 대기 중</li>
 *   <li>{@code MOVING} — 이동 중</li>
 *   <li>{@code COLLECTING} — 쓰레기 수거 중</li>
 *   <li>{@code CHARGING} — 충전 중</li>
 *   <li>{@code ERROR} — 오류 상태</li>
 *   <li>{@code DISCONNECTED} — 비정상 단절 (LWT 자동 발행)</li>
 * </ul>
 *
 * @since 2026-05
 */
public enum RobotState {

    IDLE,
    MOVING,
    COLLECTING,
    CHARGING,
    ERROR,
    DISCONNECTED;

    /**
     * IoT payload 문자열(대소문자 무관)을 RobotState로 변환한다.
     *
     * @param value IoT payload state 필드 값
     * @return 대응하는 RobotState
     * @throws IllegalArgumentException 매핑되지 않는 값인 경우
     * @since 2026-05
     */
    public static RobotState from(final String value) {
        return RobotState.valueOf(value.toUpperCase());
    }
}
