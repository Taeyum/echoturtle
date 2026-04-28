package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import kr.echoturtle.monolithicapp.notification.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 알림 JPA 리포지토리.
 *
 * <p>cursor 기반 페이지네이션, 읽음 처리, 일괄 읽음 처리를 지원한다.
 * 인덱스 {@code notifications_user_cursor_idx(user_id, created_at DESC, id DESC)}를 활용한다.</p>
 *
 * @since 2026-04-28
 */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * 첫 페이지 알림 목록을 조회한다 (ALL 필터, cursor 없음).
     *
     * @param userId 수신자 사용자 ID
     * @param size   조회할 최대 건수
     * @return 조회된 알림 목록
     * @since 2026-04-28
     */
    @Query(value = """
            SELECT * FROM notifications
            WHERE user_id = :userId
            ORDER BY created_at DESC, id DESC
            LIMIT :size
            """,
            nativeQuery = true)
    List<Notification> findFirstPageAll(
            @Param("userId") UUID userId,
            @Param("size") int size
    );

    /**
     * cursor 이후 알림 목록을 조회한다 (ALL 필터).
     *
     * @param userId     수신자 사용자 ID
     * @param cursorDate cursor 기준 생성 시각
     * @param cursorId   cursor 기준 알림 ID
     * @param size       조회할 최대 건수
     * @return 조회된 알림 목록
     * @since 2026-04-28
     */
    @Query(value = """
            SELECT * FROM notifications
            WHERE user_id = :userId
              AND (created_at, id) < (:cursorDate\\:\\:timestamptz, :cursorId\\:\\:uuid)
            ORDER BY created_at DESC, id DESC
            LIMIT :size
            """,
            nativeQuery = true)
    List<Notification> findByCursorAll(
            @Param("userId") UUID userId,
            @Param("cursorDate") OffsetDateTime cursorDate,
            @Param("cursorId") UUID cursorId,
            @Param("size") int size
    );

    /**
     * 첫 페이지 읽지 않은 알림 목록을 조회한다 (UNREAD 필터, cursor 없음).
     *
     * @param userId 수신자 사용자 ID
     * @param size   조회할 최대 건수
     * @return 조회된 읽지 않은 알림 목록
     * @since 2026-04-28
     */
    @Query(value = """
            SELECT * FROM notifications
            WHERE user_id = :userId
              AND read_at IS NULL
            ORDER BY created_at DESC, id DESC
            LIMIT :size
            """,
            nativeQuery = true)
    List<Notification> findFirstPageUnread(
            @Param("userId") UUID userId,
            @Param("size") int size
    );

    /**
     * cursor 이후 읽지 않은 알림 목록을 조회한다 (UNREAD 필터).
     *
     * @param userId     수신자 사용자 ID
     * @param cursorDate cursor 기준 생성 시각
     * @param cursorId   cursor 기준 알림 ID
     * @param size       조회할 최대 건수
     * @return 조회된 읽지 않은 알림 목록
     * @since 2026-04-28
     */
    @Query(value = """
            SELECT * FROM notifications
            WHERE user_id = :userId
              AND read_at IS NULL
              AND (created_at, id) < (:cursorDate\\:\\:timestamptz, :cursorId\\:\\:uuid)
            ORDER BY created_at DESC, id DESC
            LIMIT :size
            """,
            nativeQuery = true)
    List<Notification> findByCursorUnread(
            @Param("userId") UUID userId,
            @Param("cursorDate") OffsetDateTime cursorDate,
            @Param("cursorId") UUID cursorId,
            @Param("size") int size
    );

    /**
     * 읽지 않은 알림 수를 반환한다.
     *
     * @param userId 수신자 사용자 ID
     * @return 읽지 않은 알림 수
     * @since 2026-04-28
     */
    long countByUserIdAndReadAtIsNull(UUID userId);

    /**
     * 읽지 않은 알림을 읽음 처리한다.
     *
     * <p>이미 읽은 알림은 갱신하지 않는다.</p>
     *
     * @param id     알림 ID
     * @param userId 수신자 사용자 ID
     * @param readAt 읽음 처리 시각
     * @return 갱신된 행 수 (0 또는 1)
     * @since 2026-04-28
     */
    @Modifying
    @Query("UPDATE Notification n SET n.readAt = :readAt WHERE n.id = :id AND n.userId = :userId AND n.readAt IS NULL")
    int markReadIfUnread(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("readAt") OffsetDateTime readAt
    );

    /**
     * ID와 사용자 ID로 알림을 조회한다.
     *
     * @param id     알림 ID
     * @param userId 사용자 ID
     * @return 알림 엔티티; 존재하지 않으면 empty
     * @since 2026-04-28
     */
    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);

    /**
     * 읽지 않은 알림을 최대 500건씩 일괄 읽음 처리한다.
     *
     * <p>chunk 단위 반복 처리에서 사용한다. TransactionTemplate 안에서 호출해야 한다.</p>
     *
     * @param userId 사용자 ID
     * @param readAt 읽음 처리 시각
     * @return 갱신된 행 수
     * @since 2026-04-28
     */
    @Modifying
    @Query(value = """
            WITH targets AS (
              SELECT id FROM notifications
              WHERE user_id = :userId AND read_at IS NULL
              ORDER BY id
              LIMIT 500
            )
            UPDATE notifications SET read_at = :readAt
            WHERE id IN (SELECT id FROM targets)
            """,
            nativeQuery = true)
    int markAllReadChunk(
            @Param("userId") UUID userId,
            @Param("readAt") OffsetDateTime readAt
    );
}
