package kr.echoturtle.robotcollection.infrastructure.persistence.enums;

/**
 * 쓰레기 검출 상태 열거형.
 *
 * <p>{@code robot_collection.trash_detection.detection_status} CHECK 제약과 1:1 정합한다.</p>
 *
 * <p>LOST 상태는 누적 수거 집계에서 제외된다. 후속 cumulative endpoint 에서
 * {@code countByRaidIdAndDetectionStatusNot(raidId, LOST)} 로 활성 검출 건수를 산출한다.</p>
 *
 * @since 2026-05-17
 */
public enum DetectionStatus {

    /** 최초 검출됨 — 카메라/센서가 처음 인식한 상태. */
    DETECTED,

    /** 추적 중 — 이전 프레임에서 동일 객체로 연결하여 추적 중인 상태. */
    TRACKED,

    /** 소실됨 — 추적이 끊겨 시야에서 사라진 상태. 누적 집계 제외 대상. */
    LOST
}
