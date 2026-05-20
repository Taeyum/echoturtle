package kr.echoturtle.engagement.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.QueryHint;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 레이드 JPA Repository.
 *
 * <p>{@link #findByIdForUpdate}는 상태 전이용 Pessimistic Write Lock 을 획득한다.
 * Lock 획득 순서를 ID 오름차순으로 통일하여 Deadlock 을 방지한다.</p>
 *
 * @since 2026-05-11
 */
public interface RaidRepository extends JpaRepository<Raid, UUID> {

    /**
     * 레이드 유형으로 페이지 조회한다.
     *
     * @param raidType 레이드 유형
     * @param pageable 페이지 설정
     * @return 레이드 페이지
     * @since 2026-05-11
     */
    Page<Raid> findByRaidType(RaidType raidType, Pageable pageable);

    /**
     * 레이드 유형과 상태로 페이지 조회한다.
     *
     * @param raidType 레이드 유형
     * @param status   레이드 상태
     * @param pageable 페이지 설정
     * @return 레이드 페이지
     * @since 2026-05-11
     */
    Page<Raid> findByRaidTypeAndStatus(RaidType raidType, RaidStatus status, Pageable pageable);

    @Query("""
            SELECT r
            FROM Raid r
            WHERE r.raidType = :raidType
              AND r.status IN :statuses
              AND (r.endAt IS NULL OR r.endAt > :now)
            """)
    List<Raid> findVisibleByRaidTypeAndStatusIn(
            @Param("raidType") RaidType raidType,
            @Param("statuses") List<RaidStatus> statuses,
            @Param("now") OffsetDateTime now);

    /**
     * 상태로 조회하여 시작 일시 내림차순으로 반환한다.
     *
     * @param status 레이드 상태
     * @return 레이드 목록
     * @since 2026-05-11
     */
    List<Raid> findByStatusOrderByStartAtDesc(RaidStatus status);

    /**
     * 유형과 상태가 일치하는 최신 레이드를 단건 조회한다.
     *
     * @param raidType 레이드 유형
     * @param status   레이드 상태
     * @return 시작 일시가 가장 최근인 레이드
     * @since 2026-05-11
     */
    Optional<Raid> findTopByRaidTypeAndStatusOrderByStartAtDesc(RaidType raidType, RaidStatus status);

    /**
     * endAt 필터를 포함하여 유형·상태가 일치하는 레이드를 조회한다.
     *
     * <p>{@code endAt IS NULL} 인 레이드는 만료되지 않은 것으로 간주하여 결과에 포함한다.
     * {@code endAt > now} 조건으로 이미 만료된 레이드를 DB 레벨에서 제거하여
     * 스케줄러 지연 시에도 만료 레이드가 노출되지 않는다.</p>
     *
     * @param raidType 레이드 유형
     * @param status   레이드 상태
     * @param now      현재 시각 (endAt 비교 기준)
     * @param pageable 조회 크기 제한 (top 1 조회 시 {@code PageRequest.of(0, 1)})
     * @return 만료되지 않은 레이드 목록 (startAt 내림차순)
     * @since 2026-05-16
     */
    @Query("""
            SELECT r
            FROM Raid r
            WHERE r.raidType = :raidType
              AND r.status = :status
              AND (r.endAt IS NULL OR r.endAt > :now)
            ORDER BY r.startAt DESC
            """)
    List<Raid> findVisibleActiveRaids(
            @Param("raidType") RaidType raidType,
            @Param("status") RaidStatus status,
            @Param("now") OffsetDateTime now,
            Pageable pageable);

    /**
     * 복수 상태로 조회하여 예정 일시 오름차순으로 반환한다.
     *
     * @param statuses 레이드 상태 목록
     * @return 레이드 목록
     * @since 2026-05-11
     */
    List<Raid> findByStatusInOrderByScheduledAtAsc(List<RaidStatus> statuses);

    /**
     * 생성자 ID와 레이드 유형으로 페이지 조회한다.
     *
     * @param creatorId 생성자 ID
     * @param raidType  레이드 유형
     * @param pageable  페이지 설정
     * @return 레이드 페이지
     * @since 2026-05-11
     */
    Page<Raid> findByCreatorIdAndRaidType(UUID creatorId, RaidType raidType, Pageable pageable);

    /**
     * 상태 전이용 Pessimistic Write Lock 으로 단건 조회한다.
     *
     * @param id 레이드 ID
     * @return 잠금 획득된 레이드 Optional
     * @since 2026-05-11
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Raid r where r.id = :id")
    Optional<Raid> findByIdForUpdate(@Param("id") UUID id);

    /**
     * 특정 상태인 레이드 수를 반환한다.
     *
     * @param status 조회할 레이드 상태
     * @return 해당 상태의 레이드 수
     * @since 2026-05-11
     */
    long countByStatus(RaidStatus status);

    /**
     * endAt 필터를 포함하여 유형·상태가 일치하는 레이드 수를 집계한다.
     *
     * <p>{@code endAt IS NULL} 인 레이드는 만료되지 않은 것으로 간주하여 집계에 포함한다.
     * monolithic 의 {@code countByStatus(ACTIVE)} 와 달리 만료 레이드를 제외하여 정확도를 높인다.</p>
     *
     * @param raidType 레이드 유형
     * @param status   레이드 상태
     * @param now      현재 시각 (endAt 비교 기준)
     * @return 만료되지 않은 해당 유형·상태 레이드 수
     * @since 2026-05-16
     */
    @Query("""
            SELECT count(r)
            FROM Raid r
            WHERE r.raidType = :raidType
              AND r.status = :status
              AND (r.endAt IS NULL OR r.endAt > :now)
            """)
    long countVisibleActive(
            @Param("raidType") RaidType raidType,
            @Param("status") RaidStatus status,
            @Param("now") OffsetDateTime now);

    /**
     * 모든 유형에서 만료되지 않은 활성 레이드를 startAt 내림차순으로 페이지 조회한다.
     *
     * <p>home 화면 active 탭 전용 — 유형 필터 없이 모든 레이드를 반환한다.
     * {@code endAt IS NULL} 인 레이드는 만료되지 않은 것으로 간주하여 결과에 포함한다.</p>
     *
     * @param status   레이드 상태 (ACTIVE)
     * @param now      현재 시각 (endAt 비교 기준)
     * @param pageable 페이지 설정
     * @return 만료되지 않은 활성 레이드 페이지 (startAt 내림차순)
     * @since 2026-05-17
     */
    @Query("""
            SELECT r
            FROM Raid r
            WHERE r.status = :status
              AND (r.endAt IS NULL OR r.endAt > :now)
            ORDER BY r.startAt DESC
            """)
    Page<Raid> findActiveHomeRaids(
            @Param("status") RaidStatus status,
            @Param("now") OffsetDateTime now,
            Pageable pageable);

    /**
     * 예정 레이드를 scheduledAt 오름차순으로 조회한다.
     *
     * <p>home 화면 idle 탭 전용 — {@code PageRequest.of(0, 5)} 로 상위 5건만 반환한다.</p>
     *
     * @param status   레이드 상태 (SCHEDULED)
     * @param pageable 페이지 설정 (크기 = 5 고정)
     * @return SCHEDULED 상태 레이드 목록 (scheduledAt 오름차순)
     * @since 2026-05-17
     */
    @Query("""
            SELECT r
            FROM Raid r
            WHERE r.status = :status
            ORDER BY r.scheduledAt ASC
            """)
    List<Raid> findIdleHomeRaids(
            @Param("status") RaidStatus status,
            Pageable pageable);

    /**
     * 지정 상태이면서 endAt 이 기준 시각보다 이전인 만료 레이드 ID 목록을 조회한다.
     *
     * <p>자동 완료/취소 스케줄러가 chunk 단위로 호출한다.
     * ID 오름차순 정렬로 처리 순서를 결정론적으로 유지하여 운영 추적을 용이하게 한다.</p>
     *
     * @param status   필터링할 레이드 상태
     * @param now      만료 기준 시각 (endAt &lt; now 조건)
     * @param pageable chunk 크기 페이지 설정 (PageRequest.of(0, chunkSize))
     * @return 만료된 레이드 ID 목록
     * @since 2026-05-11
     */
    @Query("SELECT r.id FROM Raid r WHERE r.status = :status AND r.endAt < :now ORDER BY r.id ASC")
    List<UUID> findExpiredRaidIdsByStatus(
            @Param("status") RaidStatus status,
            @Param("now") OffsetDateTime now,
            Pageable pageable);

    /**
     * 스케줄러 자동 취소용 Pessimistic Write Lock 으로 단건 조회한다.
     *
     * <p>{@link #findByIdForUpdate} 와 동일한 Lock 이지만 timeout hint 를 명시적으로 선언한다.
     * Lock 획득 순서를 ID 오름차순으로 통일하여 Deadlock 을 방지한다.</p>
     *
     * @param id 레이드 ID
     * @return 잠금 획득된 레이드 Optional
     * @since 2026-05-11
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select r from Raid r where r.id = :id")
    Optional<Raid> findByIdForScheduledUpdate(@Param("id") UUID id);

    /**
     * 스케줄러 자동 완료용 Pessimistic Write Lock 으로 단건 조회한다.
     *
     * <p>{@link #findByIdForScheduledUpdate} 와 lock 패턴은 동일하지만
     * ACTIVE → COMPLETED 전이의 호출 지점 의도를 분리하기 위해 별도 메서드로 둔다.
     * Lock 획득 순서를 ID 오름차순으로 통일하여 Deadlock 을 방지한다.</p>
     *
     * @param id 레이드 ID
     * @return 잠금 획득된 레이드 Optional
     * @since 2026-05-20
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select r from Raid r where r.id = :id")
    Optional<Raid> findByIdForActiveUpdate(@Param("id") UUID id);
}
