package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * Role 변경 시 대상 사용자의 모든 Refresh Token family 를 폐기한다.
 *
 * <p>Refresh Token 폐기는 외부 시스템(Redis) 호출이므로 DB 트랜잭션 commit 이후
 * AFTER_COMMIT 훅에서 수행한다.
 * 트랜잭션이 롤백되면 폐기는 실행되지 않는다 — 역할 변경 자체가 commit 되지 않았으므로 정합하다.</p>
 *
 * <p>afterCommit Redis 폐기 실패 시 error log 와 metric/alert 대상으로 기록하며,
 * outbox 재시도는 별도 후속 Story 로 분리한다.</p>
 *
 * <p>설계 근거: transaction-management.md §1 — 외부 API/HTTP 호출은 트랜잭션 밖에서 수행.</p>
 *
 * @since 2026-04-30
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RoleChangeTokenRevoker implements RoleChangeTokenRevocationPort {

    private final RefreshTokenStore rtStore;

    /**
     * 현재 트랜잭션 commit 이후 사용자의 모든 Refresh Token family 를 폐기하도록 등록한다.
     *
     * <p>활성 트랜잭션이 있으면 AFTER_COMMIT 시점에 폐기를 등록하고,
     * 활성 트랜잭션이 없으면 즉시 폐기한다.</p>
     *
     * @param userId 대상 사용자 ID
     */
    @Override
    public void revokeAllForUserAfterCommit(final UUID userId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    RoleChangeTokenRevoker.this.revokeNow(userId);
                }
            });
        } else {
            this.revokeNow(userId);
        }
    }

    private void revokeNow(final UUID userId) {
        try {
            this.rtStore.revokeAllForUser(userId);
            log.info("Refresh Token 폐기 완료 — userId={}", userId);
        } catch (final RuntimeException e) {
            log.error("Refresh Token 폐기 실패 — userId={}, manualRetryRequired=true", userId, e);
            // TODO metric: admin.role_change.refresh_token_revoke.failure
            // Outbox 재시도는 별도 후속 Story 로 분리한다.
        }
    }
}
