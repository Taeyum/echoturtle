package kr.echoturtle.monolithicapp.user.domain;

/**
 * 사용자 계정 상태를 나타내는 열거형.
 *
 * <p>V1__init_schema.sql의 {@code users_account_state_chk} 제약과 일치한다.</p>
 *
 * @since 2026-04-23
 */
public enum AccountState {

    /** 게스트 사용자 — OAuth 인증 전 임시 상태. */
    GUEST,

    /** 등록 회원 — OAuth 인증 완료 후 상태. */
    REGISTERED
}
