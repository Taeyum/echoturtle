package kr.echoturtle.auth.infrastructure.persistence;

/**
 * Refresh Token rotation 결과.
 *
 * @since 2026-05-10
 */
public enum RotateResult {

    /** 정상 rotation 완료. */
    ROTATED,

    /** 재사용 감지 — family 탈취 의심. */
    REUSE_DETECTED,

    /** oldJti 가 VALID 상태가 아님. */
    INVALID,

    /** family pointer 가 존재하지 않음. */
    FAMILY_NOT_FOUND
}
