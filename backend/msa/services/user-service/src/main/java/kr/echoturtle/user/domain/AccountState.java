package kr.echoturtle.user.domain;

/**
 * 사용자 계정 상태를 나타내는 열거형.
 *
 * <p>GUEST: 최초 방문 — 소셜 로그인 미완료 상태.
 * REGISTERED: 소셜 OAuth 연결 완료 — 닉네임 설정 가능 상태.</p>
 *
 * @since 2026-05-10
 */
public enum AccountState {

    /** 최초 방문 게스트 상태 — 소셜 로그인 미완료. */
    GUEST,

    /** 소셜 OAuth 연결 완료 — 정식 회원. */
    REGISTERED
}
