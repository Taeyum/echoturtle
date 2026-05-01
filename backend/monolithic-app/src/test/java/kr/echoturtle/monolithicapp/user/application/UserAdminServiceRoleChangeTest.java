package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.CommonErrorCode;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.dto.RoleChangeResponse;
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

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * {@link UserAdminServiceImpl#changeRole(UUID, UUID, String)} 단위 테스트.
 *
 * @since 2026-05-01
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserAdminService 역할 변경 단위 테스트")
class UserAdminServiceRoleChangeTest {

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
    @DisplayName("등록 사용자 역할을 변경하고 이전/신규 역할과 토큰 폐기 요청 여부를 반환한다")
    void changeRole_updatesRoleAndReturnsResponse() {
        // Given
        final User target = buildUser(this.targetId, "target@example.com", UserRole.USER, AccountState.REGISTERED);
        given(this.userRepository.findByIdForUpdate(this.targetId)).willReturn(Optional.of(target));

        // When
        final RoleChangeResponse response = this.service.changeRole(this.requesterId, this.targetId, " ADMIN ");

        // Then
        assertThat(response.id()).isEqualTo(this.targetId);
        assertThat(response.email()).isEqualTo("target@example.com");
        assertThat(response.previousRole()).isEqualTo(UserRole.USER.name());
        assertThat(response.newRole()).isEqualTo(UserRole.ADMIN.name());
        assertThat(response.refreshTokenRevocationRequested()).isTrue();
        assertThat(target.getRole()).isEqualTo(UserRole.ADMIN);

        verify(this.authorizationGuard).requireCurrentSuperAdmin(this.requesterId);
        verify(this.lockRepository).lockRoleChange();
        verify(this.userRepository).findByIdForUpdate(this.targetId);
        verify(this.revocationPort).revokeAllForUserAfterCommit(this.targetId);
    }

    @Test
    @DisplayName("요청자 자신의 역할 변경은 락 획득 전에 차단한다")
    void changeRole_whenTargetIsRequester_throwsCannotChangeOwnRoleBeforeLock() {
        // When & Then
        assertThatThrownBy(() -> this.service.changeRole(this.requesterId, this.requesterId, UserRole.ADMIN))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(UserAdminErrorCode.CANNOT_CHANGE_OWN_ROLE));

        verify(this.authorizationGuard).requireCurrentSuperAdmin(this.requesterId);
        verify(this.lockRepository, never()).lockRoleChange();
        verifyNoInteractions(this.userRepository, this.revocationPort);
    }

    @Test
    @DisplayName("대상 사용자가 없으면 관리자 전용 NOT_FOUND 코드로 실패하고 토큰 폐기를 요청하지 않는다")
    void changeRole_whenTargetMissing_throwsTargetUserNotFound() {
        // Given
        given(this.userRepository.findByIdForUpdate(this.targetId)).willReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> this.service.changeRole(this.requesterId, this.targetId, UserRole.ADMIN))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(UserAdminErrorCode.TARGET_USER_NOT_FOUND));

        verify(this.authorizationGuard).requireCurrentSuperAdmin(this.requesterId);
        verify(this.lockRepository).lockRoleChange();
        verify(this.userRepository).findByIdForUpdate(this.targetId);
        verifyNoInteractions(this.revocationPort);
    }

    @Test
    @DisplayName("동일 역할 변경은 실패하고 토큰 폐기를 요청하지 않는다")
    void changeRole_whenSameRole_throwsSameRoleNoop() {
        // Given
        final User target = buildUser(this.targetId, "target@example.com", UserRole.ADMIN, AccountState.REGISTERED);
        given(this.userRepository.findByIdForUpdate(this.targetId)).willReturn(Optional.of(target));

        // When & Then
        assertThatThrownBy(() -> this.service.changeRole(this.requesterId, this.targetId, "ADMIN"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(UserAdminErrorCode.SAME_ROLE_NOOP));

        verify(this.authorizationGuard).requireCurrentSuperAdmin(this.requesterId);
        verify(this.lockRepository).lockRoleChange();
        verify(this.userRepository).findByIdForUpdate(this.targetId);
        verifyNoInteractions(this.revocationPort);
    }

    @Test
    @DisplayName("허용되지 않는 역할 문자열은 검증 실패로 처리하고 권한 검증과 락을 수행하지 않는다")
    void changeRole_whenRoleStringInvalid_throwsValidationFailedBeforeAuthorization() {
        // When & Then
        assertThatThrownBy(() -> this.service.changeRole(this.requesterId, this.targetId, "OWNER"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(CommonErrorCode.VALIDATION_FAILED));

        verifyNoInteractions(
                this.authorizationGuard,
                this.lockRepository,
                this.userRepository,
                this.revocationPort
        );
    }

    private User buildUser(
            final UUID id,
            final String email,
            final UserRole role,
            final AccountState accountState
    ) {
        try {
            final User user = User.newRegistered(id, email, "user_" + id);
            setField(user, "role", role);
            setField(user, "accountState", accountState);
            return user;
        } catch (final Exception e) {
            throw new RuntimeException("Failed to build test user", e);
        }
    }

    private void setField(final Object target, final String fieldName, final Object value) throws Exception {
        final Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
