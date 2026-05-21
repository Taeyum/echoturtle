package kr.echoturtle.user.domain;

/**
 * 사용자 권한 역할을 나타내는 열거형.
 *
 * <p>3-tier 계층: SUPER_ADMIN (최고 관리자) &gt; ADMIN (일반 운영자) &gt; USER (일반 사용자).
 * SUPER_ADMIN 추가는 V007 Flyway 마이그레이션과 함께 적용되며,
 * {@code echoturtle.security.super-admin-bootstrap-emails} 설정으로 명시 승격한다.</p>
 *
 * @since 2026-05-10
 */
public enum UserRole {

    /** 일반 사용자. */
    USER,

    /** 일반 운영자. */
    ADMIN,

    /**
     * 최고 관리자 — 권한 변경 등 민감 작업을 수행할 수 있다.
     * bootstrap email config 매칭으로만 승격 가능하며, 임의 규칙 승격은 금지된다.
     */
    SUPER_ADMIN
}
