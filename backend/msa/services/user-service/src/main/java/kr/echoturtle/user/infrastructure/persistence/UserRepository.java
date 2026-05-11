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
}
