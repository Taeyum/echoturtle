package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.error.UserAdminErrorCode;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserAdminLockRepository;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;

/**
 * {@link UserAdminServiceImpl} 마지막 SUPER_ADMIN 보호 단위 테스트.
 *
 * <p>advisory lock 이 실제 PostgreSQL 에서 동작하는지 검증하는 동시성 통합 테스트는
 * {@link RoleChangeConcurrencyIT} 에서 별도 수행한다.</p>
 *
 * @since 2026-04-30
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserAdminService 마지막 SUPER_ADMIN 보호 단위 테스트")
class UserAdminServiceLastSuperAdminTest {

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

    /**
     * 테스트용 User 를 리플렉션으로 생성한다.
     *
     * @param id           사용자 ID
     * @param role         설정할 역할
     * @param accountState 설정할 계정 상태
     * @return User 인스턴스
     */
    private User buildRegisteredUser(final UUID id, final UserRole role, final AccountState accountState) {
        try {
            final User user = User.newRegistered(id, id + "@example.com", "user_" + id);
            setField(user, "role", role);
            setField(user, "accountState", accountState);
            return user;
        } catch (final Exception e) {
            throw new RuntimeException("테스트 픽스처 생성 실패", e);
        }
    }

    private void setField(final Object target, final String fieldName, final Object value) throws Exception {
        final Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Nested
    @DisplayName("Happy Path — 정상 강등")
    class HappyPath {

        @Test
        @DisplayName("SUPER_ADMIN 이 2명일 때 한 명을 USER 로 강등하면 성공한다")
        void demoteOneSuperAdmin_whenTwoExist_succeeds() {
            // Given
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
            doNothing().when(lockRepository).lockRoleChange();

            final User target = buildRegisteredUser(targetId, UserRole.SUPER_ADMIN, AccountState.REGISTERED);
            given(userRepository.findByIdForUpdate(targetId)).willReturn(Optional.of(target));
            given(userRepository.countActiveByRoleAndState(UserRole.SUPER_ADMIN, AccountState.REGISTERED))
                    .willReturn(2L);
            doNothing().when(revocationPort).revokeAllForUserAfterCommit(targetId);

            // When & Then
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> service.changeRole(requesterId, targetId, UserRole.USER)
            ).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("SUPER_ADMIN 이 아닌 사용자를 SUPER_ADMIN 으로 승격하면 마지막 SUPER_ADMIN 검사를 건너뛴다")
        void promoteToSuperAdmin_skipsLastSuperAdminCheck() {
            // Given
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
            doNothing().when(lockRepository).lockRoleChange();

            final User target = buildRegisteredUser(targetId, UserRole.ADMIN, AccountState.REGISTERED);
            given(userRepository.findByIdForUpdate(targetId)).willReturn(Optional.of(target));
            doNothing().when(revocationPort).revokeAllForUserAfterCommit(targetId);

            // When & Then
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> service.changeRole(requesterId, targetId, UserRole.SUPER_ADMIN)
            ).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("Negative — 마지막 SUPER_ADMIN 강등 차단")
    class NegativePath {

        @Test
        @DisplayName("마지막 SUPER_ADMIN 은 강등할 수 없다")
        void cannotDemoteLastSuperAdmin() {
            // Given: SUPER_ADMIN count = 1
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
            doNothing().when(lockRepository).lockRoleChange();

            final User target = buildRegisteredUser(targetId, UserRole.SUPER_ADMIN, AccountState.REGISTERED);
            given(userRepository.findByIdForUpdate(targetId)).willReturn(Optional.of(target));
            given(userRepository.countActiveByRoleAndState(UserRole.SUPER_ADMIN, AccountState.REGISTERED))
                    .willReturn(1L);

            // When & Then: ADMIN_USER_005
            assertThatThrownBy(() -> service.changeRole(requesterId, targetId, UserRole.USER))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(UserAdminErrorCode.CANNOT_REMOVE_LAST_SUPER_ADMIN);
                    });
        }

        @Test
        @DisplayName("SUPER_ADMIN count 가 0 이더라도 강등을 거부한다")
        void cannotDemoteWhenCountIsZero() {
            // Given: 비정상 상태 (count = 0) 에서도 방어한다
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
            doNothing().when(lockRepository).lockRoleChange();

            final User target = buildRegisteredUser(targetId, UserRole.SUPER_ADMIN, AccountState.REGISTERED);
            given(userRepository.findByIdForUpdate(targetId)).willReturn(Optional.of(target));
            given(userRepository.countActiveByRoleAndState(UserRole.SUPER_ADMIN, AccountState.REGISTERED))
                    .willReturn(0L);

            // When & Then
            assertThatThrownBy(() -> service.changeRole(requesterId, targetId, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(UserAdminErrorCode.CANNOT_REMOVE_LAST_SUPER_ADMIN);
                    });
        }

        @Test
        @DisplayName("자기 자신의 role 은 변경할 수 없다")
        void cannotChangeOwnRole() {
            // Given
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);

            // When & Then: ADMIN_USER_001
            assertThatThrownBy(() -> service.changeRole(requesterId, requesterId, UserRole.USER))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(UserAdminErrorCode.CANNOT_CHANGE_OWN_ROLE);
                    });
        }

        @Test
        @DisplayName("현재 role 과 동일한 role 로 변경하면 SAME_ROLE_NOOP 으로 거부된다")
        void sameRoleNoop() {
            // Given
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
            doNothing().when(lockRepository).lockRoleChange();

            final User target = buildRegisteredUser(targetId, UserRole.ADMIN, AccountState.REGISTERED);
            given(userRepository.findByIdForUpdate(targetId)).willReturn(Optional.of(target));

            // When & Then: ADMIN_USER_003
            assertThatThrownBy(() -> service.changeRole(requesterId, targetId, UserRole.ADMIN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(UserAdminErrorCode.SAME_ROLE_NOOP);
                    });
        }

        @Test
        @DisplayName("익명화된 사용자의 role 은 변경할 수 없다")
        void cannotChangeAnonymizedUserRole() throws Exception {
            // Given
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
            doNothing().when(lockRepository).lockRoleChange();

            final User target = buildRegisteredUser(targetId, UserRole.ADMIN, AccountState.REGISTERED);
            setField(target, "anonymizedAt", java.time.Instant.now());
            given(userRepository.findByIdForUpdate(targetId)).willReturn(Optional.of(target));

            // When & Then: ADMIN_USER_004
            assertThatThrownBy(() -> service.changeRole(requesterId, targetId, UserRole.USER))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(UserAdminErrorCode.TARGET_USER_ANONYMIZED);
                    });
        }

        @Test
        @DisplayName("GUEST 상태 사용자의 role 은 변경할 수 없다")
        void cannotChangeGuestUserRole() {
            // Given
            doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
            doNothing().when(lockRepository).lockRoleChange();

            final User target = buildRegisteredUser(targetId, null, AccountState.GUEST);
            given(userRepository.findByIdForUpdate(targetId)).willReturn(Optional.of(target));

            // When & Then: ADMIN_USER_002
            assertThatThrownBy(() -> service.changeRole(requesterId, targetId, UserRole.USER))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(UserAdminErrorCode.CANNOT_CHANGE_GUEST_ROLE);
                    });
        }
    }
}
