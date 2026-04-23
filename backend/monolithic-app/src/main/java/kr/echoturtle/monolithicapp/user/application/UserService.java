package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;

import java.util.Optional;
import java.util.UUID;

/**
 * 사용자 도메인 서비스 인터페이스.
 *
 * <p>Issue 03 (User 도메인)에서 구현체가 추가된다. 현재는 컴파일 stub이다.</p>
 *
 * @since 2026-04-23
 */
public interface UserService {

    /**
     * 게스트 사용자를 생성한다.
     *
     * @param command 게스트 생성 커맨드
     * @return 생성된 사용자 응답
     */
    UserResponse createGuest(GuestProvisionCommand command);

    /**
     * guestId로 사용자를 조회한다.
     *
     * @param guestId 게스트 세션 ID
     * @return 사용자 응답 (없으면 empty)
     */
    Optional<UserResponse> findByGuestId(UUID guestId);
}
