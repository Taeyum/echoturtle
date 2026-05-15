package kr.echoturtle.notification.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import kr.echoturtle.notification.domain.Notification;
import kr.echoturtle.notification.domain.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Notification Aggregate 저장소.
 *
 * <p>수신자 기준 조회와 일괄 읽음 처리를 지원한다.
 * 읽음 처리는 bulk update로 수행하여 N+1 방지.</p>
 *
 * @since 2026-05-10
 */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * 수신자의 알림 수신함을 생성 시각 역순으로 페이지 조회한다.
     *
     * @param recipientId 수신자 사용자 ID
     * @param pageable    페이징 정보
     * @return 알림 페이지
     */
    Page<Notification> findByRecipientIdOrderByCreatedAtDesc(UUID recipientId, Pageable pageable);

    /**
     * 수신자의 읽지 않은 알림 수를 조회한다.
     *
     * @param recipientId 수신자 사용자 ID
     * @return 읽지 않은 알림 수
     */
    long countByRecipientIdAndReadFalse(UUID recipientId);

    /**
     * 수신자의 모든 읽지 않은 알림을 읽음 처리한다.
     *
     * <p>Bulk update를 사용하여 한 번의 쿼리로 처리한다.
     * JPA 1차 캐시와 동기화를 위해 호출자가 {@code @Modifying(clearAutomatically = true)}를 확인한다.</p>
     *
     * @param recipientId 수신자 사용자 ID
     * @return 변경된 레코드 수
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Notification n SET n.read = true WHERE n.recipientId = :recipientId AND n.read = false")
    int markAllReadByRecipientId(@Param("recipientId") UUID recipientId);

    /**
     * 수신자의 읽지 않은 알림 목록을 조회한다.
     *
     * @param recipientId 수신자 사용자 ID
     * @return 읽지 않은 알림 목록 (비어있으면 빈 목록)
     */
    List<Notification> findByRecipientIdAndReadFalseOrderByCreatedAtDesc(UUID recipientId);

    /**
     * 동일 (envelopeId, recipientId, notificationType) 조합의 알림이 이미 존재하는지 확인한다.
     *
     * <p>fan-out idempotency 사전 dedup check 에 사용한다. unique constraint violation 을 사전 차단해
     * JPA EntityManager 가 transaction 을 rollback-only 로 마킹하는 것을 회피한다.
     * race window 에서는 INSERT 시 unique violation 으로 propagate 되어 Kafka 재배달로 처리된다.</p>
     *
     * @param envelopeId       CloudEvent envelope id
     * @param recipientId      수신자 사용자 ID
     * @param notificationType 알림 유형
     * @return 동일 dedup key 의 알림이 있으면 {@code true}
     */
    boolean existsByEnvelopeIdAndRecipientIdAndNotificationType(
            UUID envelopeId, UUID recipientId, NotificationType notificationType);
}
