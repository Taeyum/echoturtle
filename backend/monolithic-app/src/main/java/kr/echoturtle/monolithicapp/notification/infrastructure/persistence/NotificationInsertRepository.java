package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import kr.echoturtle.monolithicapp.notification.domain.Notification;

import java.util.Optional;
import java.util.UUID;

/**
 * dedup_key가 있는 알림 전용 native upsert 인터페이스.
 *
 * <p>{@code ON CONFLICT (user_id, dedup_key) WHERE dedup_key IS NOT NULL DO NOTHING RETURNING id}를 사용하여
 * 동일 (user_id, dedup_key) 조합의 중복 삽입을 방어한다.
 * JPA Hibernate flush 경로의 23505 예외가 트랜잭션을 rollback-only로 만드는 위험을 회피한다.</p>
 *
 * @since 2026-04-28
 */
public interface NotificationInsertRepository {

    /**
     * 알림을 삽입하고 생성된 ID를 반환한다.
     *
     * <p>dedup_key 충돌로 삽입이 무시된 경우 {@code Optional.empty()}를 반환한다.
     * 호출자는 empty 반환 시 idempotent skip으로 처리해야 한다.</p>
     *
     * @param notification 삽입할 알림 엔티티
     * @return 삽입된 알림 ID; 충돌로 무시된 경우 empty
     * @since 2026-04-28
     */
    Optional<UUID> insertOnConflictDoNothing(Notification notification);
}
