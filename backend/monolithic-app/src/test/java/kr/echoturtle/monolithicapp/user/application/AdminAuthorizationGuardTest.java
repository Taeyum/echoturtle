package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.CommonErrorCode;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;

/**
 * {@link AdminAuthorizationGuard} 단위 테스트.
 *
 * <p>stale Access Token 보유 사용자가 DB 현재 role 이 SUPER_ADMIN 이 아닐 때 거부되는지 검증한다.</p>
 *
 * @since 2026-04-30
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("AdminAuthorizationGuard 단위 테스트")
class AdminAuthorizationGuardTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AdminAuthorizationGuard guard;

    private UUID requesterId;

    @BeforeEach
    void setUp() {
        this.requesterId = UUID.randomUUID();
    }

    /**
     * 테스트용 User 인스턴스를 리플렉션으로 생성한다.
     *
     * @param role         설정할 역할
     * @param accountState 설정할 계정 상태
     * @param anonymizedAt 익명화 시각 (null 이면 비익명화)
     * @return User 인스턴스
     */
    private User buildUser(final UserRole role, final AccountState accountState, final Instant anonymizedAt) {
        try {
            final User user = User.newRegistered(this.requesterId, "test@example.com", "tester");
            setField(user, "role", role);
            setField(user, "accountState", accountState);
            setField(user, "anonymizedAt", anonymizedAt);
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
    @DisplayName("Happy Path — DB 현재 role 이 SUPER_ADMIN 인 경우")
    class HappyPath {

        @Test
        @DisplayName("DB role 이 SUPER_ADMIN, REGISTERED, 비익명화이면 예외 없이 통과한다")
        void currentSuperAdmin_passes() {
            // Given
            final User superAdmin = buildUser(UserRole.SUPER_ADMIN, AccountState.REGISTERED, null);
            given(userRepository.findById(requesterId)).willReturn(Optional.of(superAdmin));

            // When & Then
            assertThatCode(() -> guard.requireCurrentSuperAdmin(requesterId))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("Negative — stale token 보유 사용자 차단")
    class NegativePath {

        @Test
        @DisplayName("DB 현재 role 이 SUPER_ADMIN 이 아니면 stale SUPER_ADMIN token claim 이 있어도 관리자 권한을 거부한다")
        void staleSuperAdminTokenDeniedByCurrentDbRole() {
            // Given: DB role = USER (stale token 에는 SUPER_ADMIN claim 이 있다고 가정)
            final User demotedUser = buildUser(UserRole.USER, AccountState.REGISTERED, null);
            given(userRepository.findById(requesterId)).willReturn(Optional.of(demotedUser));

            // When & Then
            assertThatThrownBy(() -> guard.requireCurrentSuperAdmin(requesterId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(CommonErrorCode.FORBIDDEN);
                    });
        }

        @Test
        @DisplayName("DB 현재 role 이 ADMIN 이면 관리자 권한을 거부한다")
        void adminRoleDenied() {
            // Given
            final User adminUser = buildUser(UserRole.ADMIN, AccountState.REGISTERED, null);
            given(userRepository.findById(requesterId)).willReturn(Optional.of(adminUser));

            // When & Then
            assertThatThrownBy(() -> guard.requireCurrentSuperAdmin(requesterId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(CommonErrorCode.FORBIDDEN);
                    });
        }

        @Test
        @DisplayName("requester subject 가 DB 에 없으면 사용자 존재 여부를 노출하지 않고 403 으로 거부한다")
        void missingRequesterDeniedAsForbidden() {
            // Given: DB row 없음
            given(userRepository.findById(requesterId)).willReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> guard.requireCurrentSuperAdmin(requesterId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(CommonErrorCode.FORBIDDEN);
                    });
        }

        @Test
        @DisplayName("익명화된 사용자이면 SUPER_ADMIN role 이더라도 403 으로 거부한다")
        void anonymizedSuperAdminDenied() {
            // Given: anonymizedAt 이 설정된 사용자
            final User anonymized = buildUser(UserRole.SUPER_ADMIN, AccountState.REGISTERED, Instant.now());
            given(userRepository.findById(requesterId)).willReturn(Optional.of(anonymized));

            // When & Then
            assertThatThrownBy(() -> guard.requireCurrentSuperAdmin(requesterId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(CommonErrorCode.FORBIDDEN);
                    });
        }

        @Test
        @DisplayName("GUEST 상태 사용자이면 403 으로 거부한다")
        void guestStateDenied() {
            // Given
            final User guest = buildUser(null, AccountState.GUEST, null);
            given(userRepository.findById(requesterId)).willReturn(Optional.of(guest));

            // When & Then
            assertThatThrownBy(() -> guard.requireCurrentSuperAdmin(requesterId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        org.assertj.core.api.Assertions.assertThat(be.getErrorCode())
                                .isEqualTo(CommonErrorCode.FORBIDDEN);
                    });
        }
    }
}
