package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.ActivityLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * 활동 로그 JPA Repository.
 *
 * <p>UUIDv7 cursor pagination 을 지원한다.
 * UUIDv7 는 시간 기반 UUID 로, id 역순 정렬이 곧 생성 시각 역순 정렬과 같다.</p>
 *
 * <p>cursor 가 null 이면 처음부터 조회한다.
 * cursor 가 존재하면 해당 id 보다 작은 id 를 조회하여 이전 페이지를 반환한다.</p>
 *
 * @since 2026-05-17
 */
public interface ActivityLogRepository extends JpaRepository<ActivityLog, UUID> {

    /**
     * UUIDv7 cursor pagination 으로 활동 로그를 조회한다.
     *
     * <p>cursor 가 null 이면 최신부터, cursor 가 존재하면 해당 id 이전 항목을 조회한다.
     * size + 1 개를 조회하여 호출자가 다음 페이지 존재 여부를 판단할 수 있도록 한다.</p>
     *
     * @param userId 사용자 ID
     * @param cursor cursor ID (null 이면 처음부터 조회)
     * @param size   조회 개수 + 1 (다음 페이지 존재 여부 판단용)
     * @return 활동 로그 목록 (id 역순 정렬)
     * @since 2026-05-17
     */
    @Query("""
            SELECT a FROM ActivityLog a
            WHERE a.userId = :userId
              AND (:cursor IS NULL OR a.id < :cursor)
            ORDER BY a.id DESC
            LIMIT :size
            """)
    List<ActivityLog> findByUserIdWithCursor(
            @Param("userId") UUID userId,
            @Param("cursor") UUID cursor,
            @Param("size") int size);
}
