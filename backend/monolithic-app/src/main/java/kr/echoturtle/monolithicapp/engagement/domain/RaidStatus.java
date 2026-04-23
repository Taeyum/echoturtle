package kr.echoturtle.monolithicapp.engagement.domain;

/**
 * 레이드 진행 상태를 나타내는 열거형.
 *
 * <p>상태 전이: {@code SCHEDULED → ACTIVE → COMPLETED}, 또는 {@code SCHEDULED|ACTIVE → CANCELLED}.</p>
 *
 * @since 2026-04-23
 */
public enum RaidStatus {

    /** 예약됨 — 아직 시작 전. */
    SCHEDULED,

    /** 진행 중 — 현장 수거 활동 중. */
    ACTIVE,

    /** 완료됨 — 보상 정산 대상. */
    COMPLETED,

    /** 취소됨 — 정산 불가. */
    CANCELLED
}
