package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.PromoteCommand;
import kr.echoturtle.monolithicapp.user.dto.RegisterCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;

import java.util.Optional;
import java.util.UUID;

/**
 * 사용자 도메인 서비스 인터페이스.
 *
 * <p>Issue 04 (User 도메인)에서 구현체가 추가된다. 현재는 컴파일 stub이다.</p>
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

    /**
     * 게스트 사용자를 등록 회원으로 전환한다.
     *
     * <p>Issue 04 구현 예정. 게스트 계정의 데이터를 유지하면서 OAuth 정보를 연결한다.</p>
     *
     * @param guestUserId 전환 대상 게스트 사용자 ID
     * @param command     전환 커맨드 (이메일, externalId, provider, displayName)
     * @return 전환 완료된 사용자 응답
     * @since 2026-04-23
     */
    UserResponse promoteToRegistered(UUID guestUserId, PromoteCommand command);

    /**
     * 신규 등록 회원을 생성한다.
     *
     * <p>Issue 04 구현 예정. 게스트 세션 없이 OAuth 인증으로 직접 가입하는 경우에 사용한다.</p>
     *
     * @param command 등록 커맨드 (이메일, externalId, provider, displayName)
     * @return 생성된 사용자 응답
     * @since 2026-04-23
     */
    UserResponse createRegistered(RegisterCommand command);

    /**
     * 사용자 ID로 사용자를 조회한다.
     *
     * <p>Issue 04 구현 예정. 존재하지 않는 ID 조회 시 BusinessException을 발생시킨다.</p>
     *
     * @param userId 사용자 ID
     * @return 사용자 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 사용자가 존재하지 않는 경우
     * @since 2026-04-23
     */
    UserResponse findById(UUID userId);
}
