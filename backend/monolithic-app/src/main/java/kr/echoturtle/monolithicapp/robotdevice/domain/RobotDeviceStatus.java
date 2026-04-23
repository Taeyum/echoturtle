package kr.echoturtle.monolithicapp.robotdevice.domain;

/**
 * 로봇 디바이스의 운영 상태를 나타내는 열거형.
 *
 * <p>DB {@code robot_device.status} 컬럼의 CHECK 제약 조건과 동일한 값을 유지한다.</p>
 * <ul>
 *   <li>{@link #IDLE} — 대기 중 (수거 작업 없음)</li>
 *   <li>{@link #COLLECTING} — 쓰레기 수거 작업 진행 중</li>
 *   <li>{@link #MOVING} — 이동 중 (목적지로 주행)</li>
 *   <li>{@link #CHARGING} — 충전 중</li>
 *   <li>{@link #OFFLINE} — 네트워크 연결 끊김</li>
 *   <li>{@link #ERROR} — 하드웨어 또는 소프트웨어 오류</li>
 * </ul>
 *
 * @since 2026-04-23
 */
public enum RobotDeviceStatus {

    /** 대기 중 — 수거 작업 없이 정지한 상태. */
    IDLE,

    /** 쓰레기 수거 작업 진행 중. */
    COLLECTING,

    /** 목적지로 이동 중. */
    MOVING,

    /** 충전 중. */
    CHARGING,

    /** 오프라인 — 마지막 통신 이후 응답 없음. */
    OFFLINE,

    /** 오류 — 하드웨어 또는 소프트웨어 장애 상태. */
    ERROR
}
