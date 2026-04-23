package kr.echoturtle.monolithicapp.user.domain;

/**
 * 사용자 역할을 나타내는 열거형.
 *
 * <p>V1__init_schema.sql의 {@code users_role_chk} 제약과 일치한다.
 * GUEST 상태의 사용자는 role이 NULL이며, REGISTERED 전환 시 기본값 USER가 할당된다.</p>
 *
 * @since 2026-04-23
 */
public enum UserRole {

    /** 일반 사용자. */
    USER,

    /** 관리자. */
    ADMIN,

    /** 최고 관리자. */
    SUPER_ADMIN,

    /** 레이드 관리자 — 레이드 생성/운영 권한 보유. */
    RAID_MANAGER
}
