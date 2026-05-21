package kr.echoturtle.monolithicapp.user.application.port;

import java.util.UUID;

/**
 * 역할 변경 후 대상 사용자의 Refresh Token 폐기를 요청하는 user application port.
 *
 * <p>user 모듈은 auth 구현체나 Redis 저장 구조를 직접 알지 않는다.
 * 구현체는 auth 모듈에서 제공하며, 이 port 를 통해 의존성 방향을 역전한다.</p>
 *
 * @since 2026-04-30
 */
public interface RoleChangeTokenRevocationPort {

    /**
     * 현재 트랜잭션 commit 이후 대상 사용자의 Refresh Token family 전체 폐기를 요청한다.
     *
     * <p>활성 트랜잭션이 있으면 commit 이후에 폐기를 수행하고,
     * 활성 트랜잭션이 없으면 즉시 폐기한다.</p>
     *
     * @param userId 대상 사용자 ID
     */
    void revokeAllForUserAfterCommit(UUID userId);
}
