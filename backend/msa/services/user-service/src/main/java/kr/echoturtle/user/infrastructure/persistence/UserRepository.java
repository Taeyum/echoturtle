package kr.echoturtle.user.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.user.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/**
 * User Aggregate 저장소.
 *
 * <p>닉네임 변경 등 동시 쓰기가 발생하는 조회는 {@link #findByIdForUpdate}를 사용한다.
 * 일반 조회는 기본 JPA 메서드를 사용한다.</p>
 *
 * @since 2026-05-10
 */
public interface UserRepository extends JpaRepository<User, UUID> {

    /**
     * 지정 사용자를 제외한 활성 SUPER_ADMIN 수를 반환한다.
     *
     * <p>마지막 SUPER_ADMIN 강등 방지 로직에 사용한다.
     * 반환 값이 0 이면 강등 거부 (ADMIN_USER_004) 조건이 된다.</p>
     *
     * @param excludedUserId 제외할 사용자 ID (강등 시도 대상)
     * @return 활성 SUPER_ADMIN 수 (excludedUserId 제외)
     * @since 2026-05-19
     */
    @Query("SELECT COUNT(u) FROM User u WHERE u.role = 'SUPER_ADMIN' AND u.id <> :excludedUserId "
        + "AND u.accountState = 'REGISTERED' AND u.anonymizedAt IS NULL")
    long countActiveSuperAdminExcluding(@Param("excludedUserId") UUID excludedUserId);

    /**
     * 비관적 쓰기 락으로 사용자를 조회한다.
     *
     * <p>닉네임 변경처럼 동시 수정이 빈번한 경우 사용한다.
     * PESSIMISTIC_WRITE (SELECT FOR UPDATE)로 row 레벨 락을 획득한다.
     * 락 획득 순서는 UUID 기반으로 정렬하여 deadlock을 방지한다.</p>
     *
     * @param id 사용자 ID
     * @return 락을 획득한 {@link Optional} User
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    /**
     * 관리자 전용 전체 사용자 목록을 페이지로 조회한다.
     *
     * @param pageable 페이징 정보
     * @return 사용자 페이지
     */
    @Query("SELECT u FROM User u ORDER BY u.createdAt DESC")
    Page<User> findAllOrderByCreatedAtDesc(Pageable pageable);

    /**
     * 지정된 사용자를 제외하고 동일한 닉네임을 가진 사용자가 존재하는지 확인한다.
     *
     * <p>닉네임 중복 확인 시 자기 자신은 제외하여 현재 닉네임 재사용을 허용한다.
     * 닉네임 사용 가능 여부 판단에 사용한다.</p>
     *
     * @param nickname 검사할 닉네임
     * @param userId   제외할 사용자 ID (자기 자신)
     * @return 자기 자신을 제외한 다른 사용자가 동일 닉네임을 사용 중이면 {@code true}
     */
    boolean existsByNicknameAndIdNot(String nickname, UUID userId);

    /**
     * 닉네임 또는 이메일에 검색어를 포함하는 사용자를 페이지로 조회한다.
     *
     * <p>검색어는 대소문자 구분 없이 닉네임과 이메일에 대해 LIKE '%query%' 패턴으로 적용된다.
     * 정렬은 {@code Pageable}에 위임한다.</p>
     *
     * @param search   검색어 (null이 아닌 비어있지 않은 문자열)
     * @param pageable 페이징 및 정렬 정보
     * @return 검색 결과 페이지
     */
    @Query("SELECT u FROM User u WHERE LOWER(u.nickname) LIKE LOWER(CONCAT('%', :search, '%')) "
        + "OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<User> findByNicknameOrEmailContaining(@Param("search") String search, Pageable pageable);

    /**
     * REGISTERED 상태이고 익명화되지 않은 사용자를 이메일로 단건 조회한다.
     *
     * <p>대소문자를 구분하지 않고 조회하며, GUEST 또는 익명화된 사용자는 결과에 포함하지 않는다.
     * 관리자 이메일 단건 검색 API 에서 사용한다.</p>
     *
     * @param email 검색할 이메일 (정규화된 소문자 트림 문자열)
     * @return REGISTERED 활성 사용자 {@link Optional}
     * @since 2026-05-19
     */
    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email) "
        + "AND u.accountState = 'REGISTERED' AND u.anonymizedAt IS NULL")
    Optional<User> findRegisteredByEmailIgnoreCase(@Param("email") String email);
}
