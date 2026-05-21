package kr.echoturtle.monolithicapp.engagement.domain;

/**
 * 참여 상태를 나타내는 열거형.
 *
 * <p>상태 전이: {@code APPLIED → VERIFIED → COMPLETED}, 또는 {@code APPLIED|VERIFIED → CANCELLED}.</p>
 *
 * @since 2026-04-23
 */
public enum ParticipationStatus {

    /** 신청 완료 — QR 인증 전. */
    APPLIED,

    /** QR 인증 완료 — 현장 참여 확인됨. */
    VERIFIED,

    /** 보상 정산 완료. */
    COMPLETED,

    /** 취소됨. */
    CANCELLED
}
