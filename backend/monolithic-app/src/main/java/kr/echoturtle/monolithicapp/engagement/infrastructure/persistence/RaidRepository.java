package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 레이드 JPA Repository.
 *
 * <p>{@link #findByIdForUpdate}는 정원 체크용 Pessimistic Write Lock을 획득한다.
 * Lock 획득 순서를 ID 오름차순으로 통일하여 Deadlock을 방지한다 (transaction-management.md).</p>
 *
 * @since 2026-04-23
 */
public interface RaidRepository extends JpaRepository<Raid, UUID> {

    /**
     * 레이드 유형으로 페이지 조회한다.
     *
     * @param raidType 레이드 유형
     * @param pageable 페이지 설정
     * @return 레이드 페이지
     * @since 2026-04-23
     */
    Page<Raid> findByRaidType(RaidType raidType, Pageable pageable);

    /**
     * 레이드 유형과 상태로 페이지 조회한다.
     *
     * @param raidType 레이드 유형
     * @param status   레이드 상태
     * @param pageable 페이지 설정
     * @return 레이드 페이지
     * @since 2026-04-23
     */
    Page<Raid> findByRaidTypeAndStatus(RaidType raidType, RaidStatus status, Pageable pageable);

    /**
     * 상태로 조회하여 시작 일시 내림차순으로 반환한다 (홈 화면 표시용).
     *
     * @param status 레이드 상태
     * @return 레이드 목록
     * @since 2026-04-23
     */
    List<Raid> findByStatusOrderByStartAtDesc(RaidStatus status);

    /**
     * 유형과 상태가 일치하는 최신 레이드를 단건 조회한다.
     *
     * @param raidType 레이드 유형
     * @param status   레이드 상태
     * @return 시작 일시가 가장 최근인 레이드
     * @since 2026-04-25
     */
    Optional<Raid> findTopByRaidTypeAndStatusOrderByStartAtDesc(RaidType raidType, RaidStatus status);

    /**
     * 복수 상태로 조회하여 예정 일시 오름차순으로 반환한다.
     *
     * @param statuses 레이드 상태 목록
     * @return 레이드 목록
     * @since 2026-04-23
     */
    List<Raid> findByStatusInOrderByScheduledAtAsc(List<RaidStatus> statuses);

    /**
     * 생성자 ID와 레이드 유형으로 페이지 조회한다 (내가 만든 레이드).
     *
     * @param creatorId 생성자 ID
     * @param raidType  레이드 유형
     * @param pageable  페이지 설정
     * @return 레이드 페이지
     * @since 2026-04-23
     */
    Page<Raid> findByCreatorIdAndRaidType(UUID creatorId, RaidType raidType, Pageable pageable);

    /**
     * 정원 체크용 Pessimistic Write Lock으로 단건 조회한다.
     *
     * <p>{@code ParticipationService.apply} 에서 정원 초과 여부 확인 시 호출한다.</p>
     *
     * @param id 레이드 ID
     * @return 잠금 획득된 레이드 Optional
     * @since 2026-04-23
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Raid r where r.id = :id")
    Optional<Raid> findByIdForUpdate(@Param("id") UUID id);

    /**
     * 지정 상태 목록에 해당하는 레이드를 예정 일시 오름차순으로 최대 5건 조회한다 — 홈 화면 idle 카드용.
     *
     * <p>애플리케이션 레벨 Stream.limit(5) 대신 DB 레벨에서 TOP 5를 제한하여
     * 불필요한 전체 로우 fetch를 방지한다.</p>
     *
     * @param statuses 조회할 상태 목록 (예: SCHEDULED)
     * @return 예정 일시 오름차순 정렬된 레이드 목록 (최대 5건)
     * @since 2026-04-23
     */
    @Query("""
            select r
            from Raid r
            where r.status in :statuses
              and (r.endAt is null or r.endAt > :now)
            order by r.scheduledAt asc
            """)
    List<Raid> findFirst5VisibleByStatusInOrderByScheduledAtAsc(
            @Param("statuses") List<RaidStatus> statuses,
            @Param("now") OffsetDateTime now,
            Pageable pageable
    );

    /**
     * 특정 상태인 레이드 수를 반환한다.
     *
     * @param status 조회할 레이드 상태
     * @return 해당 상태의 레이드 수
     * @since 2026-04-26
     */
    long countByStatus(RaidStatus status);

    @Query("""
            select r.id
            from Raid r
            where r.status = :status
              and r.endAt is not null
              and r.endAt <= :now
            order by r.endAt asc
            """)
    List<UUID> findExpiredRaidIdsByStatus(@Param("status") RaidStatus status, @Param("now") OffsetDateTime now, Pageable pageable);

    /**
     * 지정한 시간 구간에 시작 예정인 레이드를 조회한다.
     *
     * <p>시작 알림 스케줄러가 중복 발송을 피하기 위해 닫힌-열린 구간
     * {@code [from, to)} 기준으로 후보 레이드 ID만 가져온다.</p>
     *
     * @param status 조회할 레이드 상태
     * @param from   조회 시작 시각(포함)
     * @param to     조회 종료 시각(미포함)
     * @param pageable 조회 상한
     * @return 시작 알림 후보 레이드 ID 목록
     * @since 2026-05-06
     */
    @Query("""
            select r.id
            from Raid r
            where r.status = :status
              and r.scheduledAt >= :from
              and r.scheduledAt < :to
            order by r.scheduledAt asc
            """)
    List<UUID> findScheduledRaidIdsByStatusAndScheduledAtBetween(
            @Param("status") RaidStatus status,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to,
            Pageable pageable);

    /**
     * creator_id 목록에 해당하는 사용자 닉네임을 일괄 조회한다 — RaidResponse 닉네임 포함용.
     *
     * <p>User 엔티티 클래스를 직접 참조하지 않도록 native query로 구현하여
     * 도메인 간 Java 의존 없이 DB 조인만 수행한다.</p>
     *
     * @param creatorIds 생성자 UUID 목록
     * @return [creator_id, nickname] 쌍의 Object[] 리스트
     * @since 2026-04-29
     */
    @Query(
        value = "SELECT u.id::text, u.nickname FROM users u WHERE u.id = ANY(CAST(:creatorIds AS uuid[]))",
        nativeQuery = true
    )
    List<Object[]> findNicknamesByCreatorIds(@Param("creatorIds") String[] creatorIds);

    /**
     * 생성자 ID 목록으로 닉네임 map을 조회한다.
     *
     * @param creatorIds 생성자 ID 목록
     * @return 생성자 ID별 닉네임 map
     * @since 2026-05-06
     */
    default Map<UUID, String> fetchCreatorNicknames(Collection<UUID> creatorIds) {
        if (creatorIds == null || creatorIds.isEmpty()) return Map.of();
        String[] ids = creatorIds.stream().map(UUID::toString).toArray(String[]::new);
        return findNicknamesByCreatorIds(ids).stream()
                .filter(row -> row[0] != null && row[1] != null)
                .collect(Collectors.toMap(
                        row -> UUID.fromString((String) row[0]),
                        row -> (String) row[1]
                ));
    }
}
