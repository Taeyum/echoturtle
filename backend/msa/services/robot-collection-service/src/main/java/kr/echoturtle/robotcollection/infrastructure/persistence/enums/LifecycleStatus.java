package kr.echoturtle.robotcollection.infrastructure.persistence.enums;

/**
 * raid_view projection 의 레이드 라이프사이클 상태 열거형.
 *
 * <p>engagement-service 의 {@code engagement.raids.status} CHECK 제약과 1:1 정합한다.</p>
 *
 * @since 2026-05-16
 */
public enum LifecycleStatus {

    /** 예약됨 — 아직 시작되지 않은 레이드. */
    SCHEDULED,

    /** 활성 — 진행 중인 레이드. */
    ACTIVE,

    /** 완료됨 — 정상 종료된 레이드. */
    COMPLETED,

    /** 취소됨 — 수동 또는 자동 취소된 레이드. */
    CANCELLED
}
