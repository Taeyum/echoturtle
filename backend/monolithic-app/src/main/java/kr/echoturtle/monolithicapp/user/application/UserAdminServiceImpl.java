package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.CommonErrorCode;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.dto.RoleChangeResponse;
import kr.echoturtle.monolithicapp.user.dto.UserSearchResponse;
import kr.echoturtle.monolithicapp.user.error.UserAdminErrorCode;
import kr.echoturtle.monolithicapp.user.error.UserErrorCode;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserAdminLockRepository;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * {@link UserAdminService} 구현체.
 *
 * <p>트랜잭션 경계 설계:</p>
 * <ul>
 *   <li>클래스 레벨 {@code @Transactional(readOnly = true)} — 조회 메서드 기본값.</li>
 *   <li>쓰기 메서드({@code changeRole})는 {@code @Transactional} 을 별도 선언한다.</li>
 *   <li>advisory lock 은 반드시 {@code changeRole} 트랜잭션 안에서 첫 번째로 획득한다.
 *       lock 획득 → target 행 비관적 쓰기 잠금 획득 → 변경 순서를 유지하여
 *       deadlock 을 방지한다.</li>
 * </ul>
 *
 * @since 2026-04-30
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserAdminServiceImpl implements UserAdminService {

    private final AdminAuthorizationGuard authorizationGuard;
    private final UserRepository userRepository;
    private final UserAdminLockRepository lockRepository;
    private final RoleChangeTokenRevocationPort revocationPort;

    /**
     * 이메일로 등록 사용자를 단건 검색한다.
     *
     * @param requesterId 요청자 사용자 ID
     * @param email       검색할 이메일
     * @return 검색된 사용자 역할 정보
     * @throws BusinessException requesterId 가 현재 SUPER_ADMIN 이 아니면 COMMON_001
     * @throws BusinessException 검색 대상이 없으면 USER_001
     */
    @Override
    public UserSearchResponse searchByEmail(final UUID requesterId, final String email) {
        Objects.requireNonNull(requesterId, "requesterId");
        final String normalizedEmail = Objects.requireNonNull(email, "email").trim();

        this.authorizationGuard.requireCurrentSuperAdmin(requesterId);

        final User user = this.userRepository.findActiveByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        if (user.getAccountState() != AccountState.REGISTERED || user.getRole() == null) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }

        final List<String> availableRoles = Arrays.stream(UserRole.values())
                .filter(role -> role != user.getRole())
                .map(UserRole::name)
                .toList();
        return new UserSearchResponse(user.getId(), user.getEmail(), user.getRole().name(), availableRoles);
    }

    /**
     * 대상 사용자의 역할을 변경한다.
     *
     * <p>advisory transaction lock 을 먼저 획득하여 동시 role 변경을 직렬화한다.
     * SUPER_ADMIN 강등 시 활성 REGISTERED SUPER_ADMIN 수가 1명 이하이면 거부한다.</p>
     *
     * @param requesterId 요청자 사용자 ID
     * @param targetId    대상 사용자 ID
     * @param newRole     변경할 새 역할
     * @return 변경 결과 응답
     * @throws BusinessException requesterId 가 현재 SUPER_ADMIN 이 아니면 COMMON_001
     * @throws BusinessException requesterId == targetId 이면 ADMIN_USER_001
     * @throws BusinessException targetId 가 존재하지 않으면 ADMIN_USER_006 (NOT_FOUND)
     * @throws BusinessException target 이 익명화된 사용자이면 ADMIN_USER_004
     * @throws BusinessException target 이 GUEST/비등록이면 ADMIN_USER_002
     * @throws BusinessException newRole 이 현재 role 과 동일하면 ADMIN_USER_003
     * @throws BusinessException 마지막 SUPER_ADMIN 을 강등하려 하면 ADMIN_USER_005
     */
    @Override
    @Transactional
    public RoleChangeResponse changeRole(final UUID requesterId, final UUID targetId, final String newRole) {
        return changeRole(requesterId, targetId, parseRole(newRole));
    }

    /**
     * 대상 사용자의 역할을 변경한다.
     *
     * <p>advisory transaction lock 을 먼저 획득하여 동시 role 변경을 직렬화한다.
     * SUPER_ADMIN 강등 시 활성 REGISTERED SUPER_ADMIN 수가 1명 이하이면 거부한다.</p>
     *
     * @param requesterId 요청자 사용자 ID
     * @param targetId    대상 사용자 ID
     * @param newRole     변경할 새 역할
     * @return 변경 결과 응답
     * @throws BusinessException requesterId 가 현재 SUPER_ADMIN 이 아니면 COMMON_001
     * @throws BusinessException requesterId == targetId 이면 ADMIN_USER_001
     * @throws BusinessException targetId 가 존재하지 않으면 ADMIN_USER_006 (NOT_FOUND)
     * @throws BusinessException target 이 익명화된 사용자이면 ADMIN_USER_004
     * @throws BusinessException target 이 GUEST/비등록이면 ADMIN_USER_002
     * @throws BusinessException newRole 이 현재 role 과 동일하면 ADMIN_USER_003
     * @throws BusinessException 마지막 SUPER_ADMIN 을 강등하려 하면 ADMIN_USER_005
     */
    @Override
    @Transactional
    public RoleChangeResponse changeRole(final UUID requesterId, final UUID targetId, final UserRole newRole) {
        Objects.requireNonNull(requesterId, "requesterId");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(newRole, "newRole");

        this.authorizationGuard.requireCurrentSuperAdmin(requesterId);

        if (requesterId.equals(targetId)) {
            throw new BusinessException(UserAdminErrorCode.CANNOT_CHANGE_OWN_ROLE);
        }

        // advisory lock 획득 — 이후 모든 role 변경 트랜잭션은 직렬화된다
        this.lockRepository.lockRoleChange();

        // 비관적 쓰기 잠금으로 target row lost update 방지
        final User target = this.userRepository.findByIdForUpdate(targetId)
                .orElseThrow(() -> new BusinessException(UserAdminErrorCode.TARGET_USER_NOT_FOUND));

        if (target.getAnonymizedAt() != null) {
            throw new BusinessException(UserAdminErrorCode.TARGET_USER_ANONYMIZED);
        }
        if (target.getAccountState() != AccountState.REGISTERED) {
            throw new BusinessException(UserAdminErrorCode.CANNOT_CHANGE_GUEST_ROLE);
        }

        final UserRole previousRole = target.getRole();
        if (previousRole == newRole) {
            throw new BusinessException(UserAdminErrorCode.SAME_ROLE_NOOP);
        }

        // SUPER_ADMIN 강등 시 최소 1명 유지 규칙 검사
        if (previousRole == UserRole.SUPER_ADMIN && newRole != UserRole.SUPER_ADMIN) {
            final long superAdminCount = this.userRepository
                    .countActiveByRoleAndState(UserRole.SUPER_ADMIN, AccountState.REGISTERED);
            if (superAdminCount <= 1) {
                throw new BusinessException(UserAdminErrorCode.CANNOT_REMOVE_LAST_SUPER_ADMIN);
            }
        }

        target.changeRole(newRole);

        // role 변경 후 대상 사용자 Refresh Token 폐기 (트랜잭션 commit 이후 실행)
        this.revocationPort.revokeAllForUserAfterCommit(targetId);

        return new RoleChangeResponse(
                target.getId(),
                target.getEmail(),
                previousRole.name(),
                newRole.name(),
                true
        );
    }

    private UserRole parseRole(final String newRole) {
        final String normalized = Objects.requireNonNull(newRole, "newRole").trim();
        try {
            return UserRole.valueOf(normalized);
        } catch (final IllegalArgumentException e) {
            throw new BusinessException(CommonErrorCode.VALIDATION_FAILED);
        }
    }
}
