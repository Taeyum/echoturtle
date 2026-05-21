package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.error.UserAdminErrorCode;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserAdminLockRepository;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link UserAdminServiceImpl#changeRole(UUID, UUID, UserRole)} guard edge case 단위 테스트.
 *
 * @since 2026-05-01
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserAdminService guard edge case 단위 테스트")
class UserAdminServiceEdgeTest {

    @Mock
    private AdminAuthorizationGuard authorizationGuard;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserAdminLockRepository lockRepository;

    @Mock
    private RoleChangeTokenRevocationPort revocationPort;

    @InjectMocks
    private UserAdminServiceImpl service;

    private UUID requesterId;
    private UUID targetId;

    @BeforeEach
    void setUp() {
        this.requesterId = UUID.randomUUID();
        this.targetId = UUID.randomUUID();
    }

    @Test
    @DisplayName("익명화된 대상 role 변경은 차단하고 token revocation 을 요청하지 않는다")
    void anonymizedTargetGuardDoesNotRevokeTokens() {
        // Given
        final User target = User.newRegistered(this.targetId, "anonymized-target@example.com", null);
        target.anonymize();
        given(this.userRepository.findByIdForUpdate(this.targetId)).willReturn(Optional.of(target));

        // When / Then
        assertThatThrownBy(() -> this.service.changeRole(this.requesterId, this.targetId, UserRole.ADMIN))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(UserAdminErrorCode.TARGET_USER_ANONYMIZED));

        verify(this.authorizationGuard).requireCurrentSuperAdmin(this.requesterId);
        verify(this.lockRepository).lockRoleChange();
        verify(this.userRepository).findByIdForUpdate(this.targetId);
        verify(this.revocationPort, never()).revokeAllForUserAfterCommit(this.targetId);
    }

    @Test
    @DisplayName("GUEST 대상 role 변경은 차단하고 token revocation 을 요청하지 않는다")
    void guestTargetGuardDoesNotRevokeTokens() {
        // Given
        final User target = User.newGuest(this.targetId, UUID.randomUUID());
        given(this.userRepository.findByIdForUpdate(this.targetId)).willReturn(Optional.of(target));

        // When / Then
        assertThatThrownBy(() -> this.service.changeRole(this.requesterId, this.targetId, UserRole.ADMIN))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(UserAdminErrorCode.CANNOT_CHANGE_GUEST_ROLE));

        verify(this.authorizationGuard).requireCurrentSuperAdmin(this.requesterId);
        verify(this.lockRepository).lockRoleChange();
        verify(this.userRepository).findByIdForUpdate(this.targetId);
        verify(this.revocationPort, never()).revokeAllForUserAfterCommit(this.targetId);
    }
}
