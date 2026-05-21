package kr.echoturtle.notification.infrastructure.persistence;

import kr.echoturtle.notification.domain.NotificationPreference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link NotificationPreference} JPA 리포지토리.
 *
 * <p>user_id 기준 단건 조회와 idempotent get-or-create native upsert 를 지원한다.</p>
 *
 * @since 2026-05-17
 */
@Repository
public interface NotificationPreferenceJpaRepository extends JpaRepository<NotificationPreference, UUID> {

    /**
     * 사용자 ID 로 환경설정을 조회한다.
     *
     * @param userId 사용자 ID
     * @return 해당 사용자의 환경설정; 없으면 {@code Optional.empty()}
     * @since 2026-05-17
     */
    Optional<NotificationPreference> findByUserId(UUID userId);

    /**
     * 환경설정 row 가 없는 경우에만 기본값으로 삽입한다 (idempotent get-or-create).
     *
     * <p>{@code INSERT ... ON CONFLICT (user_id) DO NOTHING} 으로 race condition 없이 1 row 를 보장한다.
     * 삽입 여부와 무관하게 이후 {@link #findByUserId(UUID)} 로 실제 row 를 조회해야 한다.</p>
     *
     * @param id        신규 생성 시 사용할 ID (UUIDv7)
     * @param userId    사용자 ID
     * @param createdAt 생성 시각
     * @param updatedAt 변경 시각
     * @since 2026-05-17
     */
    @Modifying
    @Query(value = """
            INSERT INTO notification_core.notification_preferences
                (id, user_id,
                 raid_notification_enabled, pickup_notification_enabled,
                 report_notification_enabled, system_notification_enabled,
                 marketing_enabled, push_notification_enabled,
                 version, created_at, updated_at)
            VALUES
                (:id, :userId,
                 TRUE, TRUE, TRUE, TRUE, FALSE, TRUE,
                 0, :createdAt, :updatedAt)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void insertDefaultIfAbsent(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("createdAt") OffsetDateTime createdAt,
            @Param("updatedAt") OffsetDateTime updatedAt
    );
}
