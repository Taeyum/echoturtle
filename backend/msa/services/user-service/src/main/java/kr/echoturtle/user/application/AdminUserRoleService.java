package kr.echoturtle.user.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.application.dto.AdminUserRoleChangeResult;
import kr.echoturtle.user.domain.AccountState;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserRole;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import jakarta.persistence.EntityManager;

/**
 * 관리자 사용자 역할 변경 유스케이스 서비스.
 *
 * <p>ADR-970 에 따른 다층 방어 전략을 구현한다:
 * <ol>
 *   <li>PostgreSQL advisory lock 으로 동시 역할 변경 직렬화</li>
 *   <li>actor DB revalidation — JWT claim 과 DB role 의 skew 감지</li>
 *   <li>마지막 SUPER_ADMIN 강등 방지 (ADMIN_USER_004)</li>
 *   <li>Outbox event 발행 (turtle.user.admin-role-changed.v1)</li>
 *   <li>트랜잭션 commit 후 auth-service RT revoke 동기 호출 (3초 timeout)</li>
 * </ol>
 * </p>
 *
 * <p>트랜잭션 범위: advisory lock 획득 + DB 변경 + Outbox INSERT 가 단일 트랜잭션.
 * auth-service RT revoke 호출은 트랜잭션 commit 이후 afterCommit() 에서 수행한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class AdminUserRoleService {

    private static final String TOPIC_ADMIN_ROLE_CHANGED = "turtle.user.admin-role-changed.v1";
    private static final Duration RT_REVOKE_TIMEOUT = Duration.ofSeconds(3);

    private final UserRepository userRepository;
    private final UuidV7Generator uuidV7Generator;
    private final OutboxPublisher outboxPublisher;
    private final EntityManager entityManager;
    private final RestClient authServiceClient;
    private final Clock clock;

    private final Counter successCounter;
    private final Counter lastAdminProtectedCounter;
    private final Counter authRevokeFailureCounter;
    private final Timer authRevokeLatencyTimer;

    /**
     * AdminUserRoleService 를 생성한다.
     *
     * @param userRepository    User 저장소
     * @param uuidV7Generator   UUIDv7 발급기
     * @param outboxPublisher   Outbox 발행자
     * @param entityManager     JPA EntityManager (native query 실행용)
     * @param authServiceClient auth-service RestClient
     * @param clock             시각 공급자
     * @param meterRegistry     Micrometer 메트릭 레지스트리
     * @since 2026-05-19
     */
    public AdminUserRoleService(
            final UserRepository userRepository,
            final UuidV7Generator uuidV7Generator,
            final OutboxPublisher outboxPublisher,
            final EntityManager entityManager,
            final RestClient authServiceClient,
            final Clock clock,
            final MeterRegistry meterRegistry
    ) {
        this.userRepository = userRepository;
        this.uuidV7Generator = uuidV7Generator;
        this.outboxPublisher = outboxPublisher;
        this.entityManager = entityManager;
        this.authServiceClient = authServiceClient;
        this.clock = clock;

        this.successCounter = meterRegistry.counter("admin.role-change.success");
        this.lastAdminProtectedCounter = meterRegistry.counter("admin.role-change.failure.last-admin-protected");
        this.authRevokeFailureCounter = meterRegistry.counter("admin.role-change.auth-revoke-failure");
        this.authRevokeLatencyTimer = meterRegistry.timer("admin.role-change.auth-revoke-latency");
    }

    /**
     * 관리자 역할을 변경한다.
     *
     * <p>ADR-970 결정에 따라 다음 검증을 순서대로 수행한다:
     * <ol>
     *   <li>actor DB revalidation (SUPER_ADMIN 확인)</li>
     *   <li>target 조회 + GUEST/익명화 검증</li>
     *   <li>자기 자신 변경 거부</li>
     *   <li>동일 역할 변경 거부</li>
     *   <li>마지막 SUPER_ADMIN 강등 거부</li>
     *   <li>advisory lock 획득</li>
     *   <li>역할 변경 + Outbox event 발행</li>
     *   <li>afterCommit: auth-service RT revoke 동기 호출</li>
     * </ol>
     * </p>
     *
     * @param actorId  요청 actor 사용자 ID (SUPER_ADMIN 이어야 함)
     * @param targetId 역할 변경 대상 사용자 ID
     * @param newRole  변경할 역할
     * @return 역할 변경 결과
     * @throws BusinessException 검증 실패 시 도메인 에러 코드와 함께
     * @since 2026-05-19
     */
    @Transactional
    public AdminUserRoleChangeResult changeRole(
            final UUID actorId,
            final UUID targetId,
            final UserRole newRole
    ) {
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(newRole, "newRole");

        // 1. actor DB revalidation — JWT claim 이후 DB role 변경 감지
        final User actor = this.userRepository.findById(actorId)
                .orElseThrow(() -> new BusinessException(AdminUserErrorCode.ADMIN_ACTOR_REVALIDATION_FAILED));
        if (actor.getRole() != UserRole.SUPER_ADMIN) {
            log.warn("actor DB revalidation 실패: actorId={}, dbRole={}", actorId, actor.getRole());
            throw new BusinessException(AdminUserErrorCode.ADMIN_ACTOR_REVALIDATION_FAILED);
        }

        // 2. advisory lock 획득 — UUID 의 leastSignificantBits 를 bigint 로 사용
        final long lockKey = targetId.getLeastSignificantBits();
        this.entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(:key)")
                .setParameter("key", lockKey)
                .getSingleResult();

        // 3. target 조회
        final User target = this.userRepository.findById(targetId)
                .orElseThrow(() -> new BusinessException(AdminUserErrorCode.ADMIN_USER_006));

        // 4. GUEST 또는 익명화 대상 검증
        if (target.getAccountState() != AccountState.REGISTERED || target.getAnonymizedAt() != null) {
            throw new BusinessException(AdminUserErrorCode.ADMIN_USER_002);
        }

        // 5. 자기 자신 변경 거부
        if (actorId.equals(targetId)) {
            throw new BusinessException(AdminUserErrorCode.ADMIN_USER_001);
        }

        // 6. 동일 역할 변경 거부
        final UserRole previousRole = target.getRole();
        if (previousRole == newRole) {
            throw new BusinessException(AdminUserErrorCode.ADMIN_USER_003);
        }

        // 7. 마지막 SUPER_ADMIN 강등 보호 — SUPER_ADMIN 강등 시도 시에만 검증
        if (previousRole == UserRole.SUPER_ADMIN && newRole != UserRole.SUPER_ADMIN) {
            final long remainingSuperAdmins = this.userRepository.countActiveSuperAdminExcluding(targetId);
            if (remainingSuperAdmins == 0) {
                this.lastAdminProtectedCounter.increment();
                throw new BusinessException(AdminUserErrorCode.ADMIN_USER_004);
            }
        }

        // 8. 역할 변경
        target.changeRole(newRole);

        // 9. Outbox event 발행 (동일 트랜잭션)
        publishAdminRoleChangedEvent(actorId, targetId, previousRole, newRole);

        this.successCounter.increment();
        log.info("역할 변경 완료: actorId={}, targetId={}, {} → {}", actorId, targetId, previousRole, newRole);

        // 10. afterCommit: auth-service RT revoke 동기 호출 (트랜잭션 밖)
        final UUID capturedTargetId = targetId;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                revokeRefreshTokensAfterCommit(capturedTargetId);
            }
        });

        return new AdminUserRoleChangeResult(
                targetId,
                target.getEmail(),
                previousRole,
                newRole,
                true
        );
    }

    /**
     * Outbox 패턴으로 AdminUserRoleChanged 이벤트를 발행한다.
     *
     * <p>호출자 트랜잭션 안에서만 호출해야 한다.</p>
     */
    private void publishAdminRoleChangedEvent(
            final UUID actorId,
            final UUID targetId,
            final UserRole previousRole,
            final UserRole newRole
    ) {
        final AdminRoleChangedPayload payload = new AdminRoleChangedPayload(
                this.uuidV7Generator.next().toString(),
                actorId,
                targetId,
                previousRole.name(),
                newRole.name(),
                OffsetDateTime.now(this.clock)
        );
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                this.uuidV7Generator.next().toString(),
                "/turtle/user-service",
                TOPIC_ADMIN_ROLE_CHANGED,
                OffsetDateTime.now(this.clock),
                payload
        );
        this.outboxPublisher.publish(
                "User",
                targetId.toString(),
                TOPIC_ADMIN_ROLE_CHANGED,
                envelope,
                targetId.toString(),
                null,
                null
        );
    }

    /**
     * 트랜잭션 commit 이후 auth-service RT revoke 를 동기 호출한다.
     *
     * <p>실패 시 ERROR 로그 + 메트릭만 기록하고 역할 변경 결과에는 영향을 주지 않는다.
     * Outbox event fallback 이 eventual revoke 를 보장한다.</p>
     */
    private void revokeRefreshTokensAfterCommit(final UUID targetId) {
        final long startNs = System.nanoTime();
        try {
            this.authServiceClient.delete()
                    .uri("/internal/auth/users/{userId}/refresh-tokens", targetId)
                    .retrieve()
                    .toBodilessEntity();
            final long elapsedNs = System.nanoTime() - startNs;
            this.authRevokeLatencyTimer.record(Duration.ofNanos(elapsedNs));
        } catch (final RestClientException e) {
            this.authRevokeFailureCounter.increment();
            log.error("[SECURITY] RT revoke 실패 — Outbox event fallback 동작 중. targetId={}, error={}",
                    targetId, e.getMessage());
        }
    }

    /**
     * AdminUserRoleChanged 이벤트 페이로드 레코드.
     *
     * @param eventId      이벤트 고유 ID
     * @param actorId      역할 변경을 수행한 actor ID
     * @param targetUserId 역할이 변경된 사용자 ID
     * @param previousRole 변경 전 역할
     * @param newRole      변경 후 역할
     * @param occurredAt   이벤트 발생 시각
     */
    public record AdminRoleChangedPayload(
            String eventId,
            UUID actorId,
            UUID targetUserId,
            String previousRole,
            String newRole,
            OffsetDateTime occurredAt
    ) {}
}
