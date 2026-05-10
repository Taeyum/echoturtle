package kr.echoturtle.user.application;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gateway가 호출하는 게스트 컨텍스트 변환 서비스.
 *
 * <p>Gateway는 쿠키(GUEST_SESSION)에서 추출한 guest_id를 이 서비스에 전달하여
 * 실제 user_id와 account_state를 얻는다.
 * 조회 전용이므로 {@code readOnly=true} 트랜잭션에서 실행된다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuestContextResolverService {

    private final UserRepository userRepository;

    /**
     * guest_id로 사용자 컨텍스트를 조회한다.
     *
     * <p>guest_id가 users 테이블의 PK와 동일하다고 가정한다.
     * 게스트 사용자가 없으면 빈 Optional을 반환하고 Gateway가 새 게스트를 생성한다.</p>
     *
     * @param guestId 게스트 세션 UUID
     * @return 사용자 컨텍스트 (없으면 비어있는 Optional)
     */
    public Optional<GuestContext> resolveByGuestId(UUID guestId) {
        Objects.requireNonNull(guestId, "guestId must not be null");
        return this.userRepository.findById(guestId)
            .map(user -> new GuestContext(
                user.getId(),
                user.getAccountState().name(),
                user.getRole().name()
            ));
    }

    /**
     * Gateway 응답으로 반환할 게스트 컨텍스트.
     *
     * @param userId       실제 사용자 ID
     * @param accountState 계정 상태
     * @param role         권한
     */
    public record GuestContext(UUID userId, String accountState, String role) {}
}
