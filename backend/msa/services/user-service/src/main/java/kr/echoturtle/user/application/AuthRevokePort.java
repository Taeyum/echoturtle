package kr.echoturtle.user.application;

import java.util.UUID;

/**
 * auth-service Refresh Token 폐기 Port (Hexagonal Architecture — Outbound Port).
 *
 * <p>탈퇴 트랜잭션 commit 직후 auth-service 에 동기 호출하여 RT 를 best-effort 로 폐기한다.
 * 실패 시 Outbox event({@code UserWithdrawn}) 로 eventual revoke 를 보장한다.</p>
 *
 * @since 2026-05-19
 */
public interface AuthRevokePort {

    /**
     * 지정한 사용자의 모든 Refresh Token 을 auth-service 에 폐기 요청한다.
     *
     * <p>네트워크 오류 또는 auth-service 장애 시에도 예외를 던지지 않고 실패를 기록한다.
     * 호출자(UserCommandService) 는 실패 여부와 무관하게 탈퇴 처리를 완료한다.</p>
     *
     * @param userId 폐기 대상 사용자 ID
     */
    void revokeAllRefreshTokens(UUID userId);
}
