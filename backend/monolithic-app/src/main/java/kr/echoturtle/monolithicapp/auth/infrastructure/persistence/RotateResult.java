package kr.echoturtle.monolithicapp.auth.infrastructure.persistence;

/**
 * Refresh Token rotation의 결과를 나타내는 열거형.
 *
 * <p>Lua 스크립트 {@code refresh-rotate.lua}가 반환하는 문자열과 1:1 대응한다.
 * {@link RefreshTokenStore#rotate}의 반환값으로 사용된다.</p>
 *
 * @since 2026-04-29
 */
public enum RotateResult {

    /** 정상 rotate. */
    ROTATED,

    /** 재사용 감지 — Lua 스크립트 내부에서 active jti REVOKED + family pointer 삭제 완료. */
    REUSE_DETECTED,

    /** oldJti 가 family 의 active 가 아니거나 상태가 비정상 (revoked/missing). */
    INVALID,

    /** family pointer 자체가 부재 (TTL 만료 등). */
    FAMILY_NOT_FOUND
}
