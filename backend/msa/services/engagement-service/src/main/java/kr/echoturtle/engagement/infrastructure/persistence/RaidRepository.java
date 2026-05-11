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
import org.springframework.data.repository.query.Param;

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
}
