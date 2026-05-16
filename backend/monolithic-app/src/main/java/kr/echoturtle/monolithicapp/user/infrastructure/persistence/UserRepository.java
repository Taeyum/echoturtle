package kr.echoturtle.monolithicapp.user.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

/**
 * {@link User} 엔티티 JPA 리포지토리.
 *
 * <p>OAuth 재로그인 중복 방지를 위한 {@code existsByEmail} 및 guestId 기반 조회를 제공한다.</p>
 *
 * @since 2026-04-23
 */
public interface UserRepository extends JpaRepository<User, UUID> {

    /**
     * guestId로 사용자를 조회한다.
     *
     * @param guestId 게스트 세션 식별자
     * @return 해당 guestId의 사용자 (없으면 empty)
     */
    Optional<User> findByGuestId(UUID guestId);

    /**
     * 이메일로 사용자를 조회한다.
     *
     * @param email 이메일 주소
     * @return 해당 이메일의 사용자 (없으면 empty)
     */
    Optional<User> findByEmail(String email);

    /**
     * 활성 사용자 이메일을 대소문자 구분 없이 조회한다.
     *
     * <p>DB unique index 가 LOWER(email) 기반이므로 관리자 검색도 같은 정책을 사용한다.
     * anonymized 사용자는 관리자 검색 결과에서 제외한다.</p>
     *
     * @param email 이메일 주소 (대소문자 무관)
     * @return 활성 사용자 (없으면 empty)
     */
    @Query("""
            select u
              from User u
             where lower(u.email) = lower(:email)
               and u.anonymizedAt is null
            """)
    Optional<User> findActiveByEmailIgnoreCase(@Param("email") String email);

    /**
     * 비관적 쓰기 잠금을 걸고 사용자를 조회한다.
     *
     * <p>다음 두 use case 에서 lost update 를 방지한다:</p>
     * <ul>
     *   <li>등록 전환 동시성 제어 (OAuth 재로그인 중복 가드)</li>
     *   <li>역할 변경 — 두 SUPER_ADMIN 이 같은 사용자를 동시에 수정할 가능성 차단
     *       ({@code UserAdminService#changeRole} 의 트랜잭션 안에서 호출)</li>
     * </ul>
     *
     * @param id 사용자 ID
     * @return 잠금 획득된 사용자 (없으면 empty)
     * @since 2026-04-25
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    /**
     * 특정 role 과 accountState 를 가진 활성 사용자 수를 조회한다.
     *
     * <p>마지막 SUPER_ADMIN 보호 정책에서 사용한다.
     * anonymized 또는 비등록 상태 사용자는 현재 유효한 관리자 수에 포함하지 않는다.</p>
     *
     * @param role         조회할 역할
     * @param accountState 조회할 계정 상태
     * @return 해당 role 과 accountState 의 활성 사용자 수
     */
    @Query("""
            select count(u)
              from User u
             where u.role = :role
               and u.accountState = :accountState
               and u.anonymizedAt is null
            """)
    long countActiveByRoleAndState(@Param("role") UserRole role, @Param("accountState") AccountState accountState);

    @Query("""
            select count(u) > 0
              from User u
             where u.nickname = :nickname
               and u.anonymizedAt is null
               and u.id <> :excludedUserId
            """)
    boolean existsActiveByNicknameExcludingUserId(@Param("nickname") String nickname,
                                                  @Param("excludedUserId") UUID excludedUserId);

    /**
     * 이메일의 존재 여부를 확인한다 (중복 가입 방지용).
     *
     * @param email 이메일 주소
     * @return 존재하면 true
     */
    boolean existsByEmail(String email);
}
