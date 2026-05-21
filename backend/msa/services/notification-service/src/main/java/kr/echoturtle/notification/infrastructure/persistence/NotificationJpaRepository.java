package kr.echoturtle.notification.infrastructure.persistence;

import kr.echoturtle.notification.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * {@link Notification} JPA 리포지토리.
 *
 * <p>{@code dedup_key} 기준 중복 발송 방지 조회를 지원한다.</p>
 *
 * @since 2026-05-17
 */
@Repository
public interface NotificationJpaRepository extends JpaRepository<Notification, UUID> {

    /**
     * dedup_key 로 알림을 조회한다.
     *
     * <p>동일 키가 이미 존재하면 신규 발송 없이 기존 알림을 반환하여 idempotent 처리한다.</p>
     *
     * @param dedupKey 중복 방지 키
     * @return 해당 키의 알림; 없으면 {@code Optional.empty()}
     * @since 2026-05-17
     */
    Optional<Notification> findByDedupKey(String dedupKey);
}
