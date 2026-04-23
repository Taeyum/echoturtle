package kr.echoturtle.monolithicapp.user.infrastructure.persistence;

import kr.echoturtle.monolithicapp.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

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
     * 이메일의 존재 여부를 확인한다 (중복 가입 방지용).
     *
     * @param email 이메일 주소
     * @return 존재하면 true
     */
    boolean existsByEmail(String email);
}
