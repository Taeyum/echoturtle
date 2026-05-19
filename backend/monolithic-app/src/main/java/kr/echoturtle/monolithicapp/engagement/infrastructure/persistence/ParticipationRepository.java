package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 참여 JPA Repository.
 *
 * <p>BR-RAID-007 보상 정산 조회: {@link #findByRaidIdAndStatusAndActorStateAtCreation}
 * 로 VERIFIED 상태의 REGISTERED 참여자만 선별한다.</p>
 *
 * @since 2026-04-23
 */
public interface ParticipationRepository extends JpaRepository<Participation, UUID> {

    /**
     * (raid_id, user_id) 조합으로 참여를 조회한다 (중복 참여 방지 확인용).
     *
     * @param raidId 레이드 ID
     * @param userId 사용자 ID
     * @return 참여 Optional
     * @since 2026-04-23
     */
    Optional<Participation> findByRaidIdAndUserId(UUID raidId, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participation p where p.id = :id")
    Optional<Participation> findByIdForUpdate(@Param("id") UUID id);

    /**
     * 레이드의 활성 참여자 수를 조회한다 (정원 체크: CANCELLED 제외).
     *
     * @param raidId   레이드 ID
     * @param statuses 집계 대상 상태 목록 (APPLIED, VERIFIED, COMPLETED)
     * @return 참여자 수
     * @since 2026-04-23
     */
    long countByRaidIdAndStatusIn(UUID raidId, List<ParticipationStatus> statuses);

    @Query("""
            SELECT COUNT(p)
            FROM Participation p
            WHERE p.status IN :statuses
              AND p.raidId IN (
                  SELECT r.id
                  FROM Raid r
                  WHERE r.raidType = :raidType
              )
            """)
    long countByRaidTypeAndStatusIn(
            @Param("raidType") RaidType raidType,
            @Param("statuses") List<ParticipationStatus> statuses);

    /**
     * 사용자의 전체 참여 이력을 페이지 조회한다.
     *
     * @param userId   사용자 ID
     * @param pageable 페이지 설정
     * @return 참여 페이지
     * @since 2026-04-23
     */
    Page<Participation> findByUserId(UUID userId, Pageable pageable);

    /**
     * 사용자의 특정 상태 참여 이력을 페이지 조회한다.
     *
     * @param userId   사용자 ID
     * @param status   참여 상태
     * @param pageable 페이지 설정
     * @return 참여 페이지
     * @since 2026-04-23
     */
    Page<Participation> findByUserIdAndStatus(UUID userId, ParticipationStatus status, Pageable pageable);

    /**
     * BR-RAID-007 보상 대상을 조회한다 — 특정 레이드에서 지정 상태 + actorStateAtCreation 필터링.
     *
     * <p>호출 예: {@code findByRaidIdAndStatusAndActorStateAtCreation(raidId, VERIFIED, REGISTERED)}</p>
     *
     * @param raidId     레이드 ID
     * @param status     참여 상태
     * @param actorState 참여 시점 계정 상태
     * @return 필터링된 참여 목록
     * @since 2026-04-23
     */
    List<Participation> findByRaidIdAndStatusAndActorStateAtCreation(
            UUID raidId, ParticipationStatus status, ActorState actorState);

    /**
     * 레이드의 특정 상태 참여 목록을 조회한다.
     *
     * @param raidId 레이드 ID
     * @param status 참여 상태
     * @return 참여 목록
     * @since 2026-04-23
     */
    List<Participation> findByRaidIdAndStatus(UUID raidId, ParticipationStatus status);

    List<Participation> findByRaidIdAndStatusIn(UUID raidId, List<ParticipationStatus> statuses);

    /**
     * (raid_id, user_id) 조합의 참여 존재 여부를 확인한다.
     *
     * @param raidId 레이드 ID
     * @param userId 사용자 ID
     * @return 존재 여부
     * @since 2026-04-23
     */
    boolean existsByRaidIdAndUserId(UUID raidId, UUID userId);

    /**
     * (raid_id, user_id) 조합의 지정 상태 참여 존재 여부를 확인한다.
     *
     * @param raidId   레이드 ID
     * @param userId   사용자 ID
     * @param statuses 허용 참여 상태 목록
     * @return 지정 상태 참여 존재 여부
     * @since 2026-05
     */
    boolean existsByRaidIdAndUserIdAndStatusIn(
            UUID raidId,
            UUID userId,
            List<ParticipationStatus> statuses);

    /**
     * 복수 레이드의 활성 참여자 수를 단일 GROUP BY 쿼리로 집계한다 — N+1 방지용 배치 조회.
     *
     * <p>단건 {@link #countByRaidIdAndStatusIn}을 반복 호출하는 대신 이 메서드로
     * 한 번의 쿼리에서 모든 레이드의 참여자 수를 조회한다.</p>
     *
     * @param raidIds  집계할 레이드 ID 목록
     * @param statuses 집계 대상 상태 목록
     * @return {@code Object[0]=raidId(UUID), Object[1]=count(Long)} 형태의 행 목록
     * @since 2026-04-23
     */
    @Query("""
            SELECT p.raidId, COUNT(p)
            FROM Participation p
            WHERE p.raidId IN :raidIds
              AND p.status IN :statuses
            GROUP BY p.raidId
            """)
    List<Object[]> countGroupByRaidId(
            @Param("raidIds") List<UUID> raidIds,
            @Param("statuses") List<ParticipationStatus> statuses);
}
