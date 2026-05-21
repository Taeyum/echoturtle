package kr.echoturtle.engagement.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.RaidType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 참여 JPA Repository.
 *
 * <p>BR-RAID-007 보상 정산 조회: {@link #findByRaidIdAndStatusAndActorStateAtCreation}
 * 로 VERIFIED 상태의 REGISTERED 참여자만 선별한다.</p>
 *
 * @since 2026-05-11
 */
public interface EngagementParticipationRepository extends JpaRepository<EngagementParticipation, UUID> {

    /**
     * (raid_id, user_id) 조합으로 참여를 조회한다 (중복 참여 방지 확인용).
     *
     * @param raidId 레이드 ID
     * @param userId 사용자 ID
     * @return 참여 Optional
     * @since 2026-05-11
     */
    Optional<EngagementParticipation> findByRaidIdAndUserId(UUID raidId, UUID userId);

    /**
     * 정원 체크용 Pessimistic Write Lock 으로 단건 조회한다.
     *
     * @param id 참여 ID
     * @return 잠금 획득된 참여 Optional
     * @since 2026-05-11
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from EngagementParticipation p where p.id = :id")
    Optional<EngagementParticipation> findByIdForUpdate(@Param("id") UUID id);

    /**
     * 레이드의 활성 참여자 수를 조회한다 (정원 체크: CANCELLED 제외).
     *
     * @param raidId   레이드 ID
     * @param statuses 집계 대상 상태 목록 (APPLIED, VERIFIED, COMPLETED)
     * @return 참여자 수
     * @since 2026-05-11
     */
    long countByRaidIdAndStatusIn(UUID raidId, List<ParticipationStatus> statuses);

    /**
     * 사용자의 전체 참여 이력을 페이지 조회한다.
     *
     * @param userId   사용자 ID
     * @param pageable 페이지 설정
     * @return 참여 페이지
     * @since 2026-05-11
     */
    Page<EngagementParticipation> findByUserId(UUID userId, Pageable pageable);

    /**
     * 사용자의 특정 상태 참여 이력을 페이지 조회한다.
     *
     * @param userId   사용자 ID
     * @param status   참여 상태
     * @param pageable 페이지 설정
     * @return 참여 페이지
     * @since 2026-05-11
     */
    Page<EngagementParticipation> findByUserIdAndStatus(UUID userId, ParticipationStatus status, Pageable pageable);

    /**
     * BR-RAID-007 보상 대상을 조회한다 — 특정 레이드에서 지정 상태 + actorStateAtCreation 필터링.
     *
     * @param raidId     레이드 ID
     * @param status     참여 상태
     * @param actorState 참여 시점 계정 상태
     * @return 필터링된 참여 목록
     * @since 2026-05-11
     */
    List<EngagementParticipation> findByRaidIdAndStatusAndActorStateAtCreation(
            UUID raidId, ParticipationStatus status, ActorState actorState);

    /**
     * 레이드의 특정 상태 목록에 해당하는 참여 목록을 조회한다.
     *
     * @param raidId   레이드 ID
     * @param statuses 참여 상태 목록
     * @return 참여 목록
     * @since 2026-05-11
     */
    List<EngagementParticipation> findByRaidIdAndStatusIn(UUID raidId, List<ParticipationStatus> statuses);

    /**
     * (raid_id, user_id) 조합의 참여 존재 여부를 확인한다.
     *
     * @param raidId 레이드 ID
     * @param userId 사용자 ID
     * @return 존재 여부
     * @since 2026-05-11
     */
    boolean existsByRaidIdAndUserId(UUID raidId, UUID userId);

    /**
     * 특정 레이드 유형과 참여 상태 목록으로 누적 참여자 수를 집계한다.
     *
     * <p>home 화면 {@code cumulativeStats.officialParticipantCount} 를 위한 쿼리이다.
     * engagement_participation 에는 raidType 컬럼이 없으므로 raids 테이블을 서브쿼리로 조인한다.</p>
     *
     * @param raidType 레이드 유형
     * @param statuses 집계 대상 참여 상태 컬렉션 (APPLIED, VERIFIED, COMPLETED)
     * @return 해당 유형 레이드의 지정 상태 참여 누적 건수
     * @since 2026-05-19
     */
    @Query("""
            SELECT COUNT(p)
            FROM EngagementParticipation p
            WHERE p.status IN :statuses
              AND p.raidId IN (
                  SELECT r.id
                  FROM Raid r
                  WHERE r.raidType = :raidType
              )
            """)
    long countByRaidTypeAndStatusIn(
            @Param("raidType") RaidType raidType,
            @Param("statuses") Collection<ParticipationStatus> statuses);

    /**
     * 복수 레이드의 활성 참여자 수를 단일 GROUP BY 쿼리로 집계한다 — N+1 방지용 배치 조회.
     *
     * @param raidIds  집계할 레이드 ID 목록
     * @param statuses 집계 대상 상태 목록
     * @return {@code Object[0]=raidId(UUID), Object[1]=count(Long)} 형태의 행 목록
     * @since 2026-05-11
     */
    @Query("""
            SELECT p.raidId, COUNT(p)
            FROM EngagementParticipation p
            WHERE p.raidId IN :raidIds
              AND p.status IN :statuses
            GROUP BY p.raidId
            """)
    List<Object[]> countGroupByRaidId(
            @Param("raidIds") List<UUID> raidIds,
            @Param("statuses") List<ParticipationStatus> statuses);
}
