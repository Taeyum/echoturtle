package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.CommonErrorCode;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 관리자 API 호출자의 현재 DB 권한을 재검증한다.
 *
 * <p>Access Token 은 role 변경 직후 자연 TTL 만료까지 stale claim 을 보유할 수 있다.
 * 일반 API 는 이 정책을 유지하지만, 관리자 API 는 보안 민감도가 높으므로 DB 현재 role 이
 * SUPER_ADMIN 인지 추가 검증한다.</p>
 *
 * <p>requester 가 DB 에 없거나 익명화·비등록 상태이면 사용자 존재 여부를 외부에 노출하지 않기 위해
 * 404 대신 403 으로 거부한다.</p>
 *
 * @since 2026-04-30
 */
@Component
@RequiredArgsConstructor
public class AdminAuthorizationGuard {

    private final UserRepository userRepository;

    /**
     * 요청자의 DB 현재 role 이 SUPER_ADMIN 인지 검증한다.
     *
     * <p>다음 조건 중 하나라도 해당하면 {@link CommonErrorCode#FORBIDDEN} 으로 거부한다:</p>
     * <ul>
     *   <li>requesterId 에 해당하는 DB row 가 없는 경우</li>
     *   <li>anonymizedAt 이 null 이 아닌 경우 (탈퇴 사용자)</li>
     *   <li>accountState 가 REGISTERED 가 아닌 경우</li>
     *   <li>role 이 SUPER_ADMIN 이 아닌 경우</li>
     * </ul>
     *
     * @param requesterId 검증할 요청자 사용자 ID
     * @throws BusinessException DB 현재 role 이 SUPER_ADMIN 조건을 충족하지 못하면 COMMON_001
     */
    @Transactional(readOnly = true)
    public void requireCurrentSuperAdmin(final UUID requesterId) {
        final User requester = this.userRepository.findById(requesterId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.FORBIDDEN));
        if (requester.getAnonymizedAt() != null
                || requester.getAccountState() != AccountState.REGISTERED
                || requester.getRole() != UserRole.SUPER_ADMIN) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }
}
