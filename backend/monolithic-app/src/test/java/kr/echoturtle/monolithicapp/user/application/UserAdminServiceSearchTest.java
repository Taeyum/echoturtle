package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.dto.UserSearchResponse;
import kr.echoturtle.monolithicapp.user.error.UserErrorCode;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;

/**
 * {@link UserAdminServiceImpl#searchByEmail(UUID, String)} 단위 테스트.
 *
 * @since 2026-05-01
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserAdminService 검색 단위 테스트")
class UserAdminServiceSearchTest {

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
    @DisplayName("이메일로 등록 사용자를 검색하고 현재 역할을 availableRoles 에서 제외한다")
    void searchByEmail_returnsRegisteredUserAndAvailableRoles() {
        // Given
        doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);

        final User target = buildUser(targetId, "target@example.com", UserRole.ADMIN, AccountState.REGISTERED);
        given(userRepository.findActiveByEmailIgnoreCase("target@example.com")).willReturn(Optional.of(target));

        // When
        final UserSearchResponse response = service.searchByEmail(requesterId, "  target@example.com  ");

        // Then
        assertThat(response.id()).isEqualTo(targetId);
        assertThat(response.email()).isEqualTo("target@example.com");
        assertThat(response.currentRole()).isEqualTo(UserRole.ADMIN.name());
        assertThat(response.availableRoles())
                .containsExactly(UserRole.USER.name(), UserRole.SUPER_ADMIN.name())
                .doesNotContain(UserRole.ADMIN.name());
        verify(authorizationGuard).requireCurrentSuperAdmin(requesterId);
    }

    @Test
    @DisplayName("검색 대상이 없으면 USER_NOT_FOUND 로 실패한다")
    void searchByEmail_whenAbsent_throwsUserNotFound() {
        // Given
        doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);
        given(userRepository.findActiveByEmailIgnoreCase("missing@example.com")).willReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> service.searchByEmail(requesterId, "missing@example.com"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(UserErrorCode.USER_NOT_FOUND));
    }

    @Test
    @DisplayName("비등록 사용자는 USER_NOT_FOUND 로 실패한다")
    void searchByEmail_whenNotRegistered_throwsUserNotFound() {
        // Given
        doNothing().when(authorizationGuard).requireCurrentSuperAdmin(requesterId);

        final User target = buildUser(targetId, "guest@example.com", null, AccountState.GUEST);
        given(userRepository.findActiveByEmailIgnoreCase("guest@example.com")).willReturn(Optional.of(target));

        // When & Then
        assertThatThrownBy(() -> service.searchByEmail(requesterId, "guest@example.com"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(UserErrorCode.USER_NOT_FOUND));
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
            throw new RuntimeException("테스트 픽스처 생성 실패", e);
        }
    }

    private void setField(final Object target, final String fieldName, final Object value) throws Exception {
        final Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
