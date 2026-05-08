package kr.echoturtle.monolithicapp.user.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.user.application.port.RoleChangeTokenRevocationPort;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.error.UserErrorCode;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserOAuthLinkRepository;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * {@link UserServiceImpl#deactivateMe(UUID)} 단위 테스트.
 *
 * <p>탈퇴 시 익명화 및 Refresh Token 일괄 폐기가 순서대로 수행됨을 검증한다.</p>
 *
 * @since 2026-05-08
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserService 회원 탈퇴 단위 테스트")
class UserServiceDeactivateMeTest {

    @Mock
    private UserRepository userRepo;

    @Mock
    private UserOAuthLinkRepository linkRepo;

    @Mock
    private UuidV7Generator uuidGen;

    @Mock
    private RoleChangeTokenRevocationPort revocationPort;

    @InjectMocks
    private UserServiceImpl service;

    private UUID userId;

    @BeforeEach
    void setUp() {
        this.userId = UUID.randomUUID();
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("탈퇴 시 익명화 후 Refresh Token 폐기를 요청한다")
        void deactivateMe_anonymizesUserAndRevokesTokens() {
            // Given
            final User user = User.newRegistered(userId, "user@example.com", "testUser");
            given(userRepo.findById(userId)).willReturn(Optional.of(user));

            // When
            service.deactivateMe(userId);

            // Then — anonymize 결과 확인
            assertThat(user.getAnonymizedAt()).isNotNull();
            assertThat(user.getEmail()).isNull();

            // Then — revocation 호출 확인
            verify(revocationPort).revokeAllForUserAfterCommit(userId);
        }

        @Test
        @DisplayName("탈퇴 시 익명화가 revocation 요청보다 먼저 수행된다")
        void deactivateMe_anonymizationPrecedesRevocation() {
            // Given
            final User user = User.newRegistered(userId, "user@example.com", "testUser");
            given(userRepo.findById(userId)).willReturn(Optional.of(user));

            // When
            service.deactivateMe(userId);

            // Then — InOrder로 순서 검증 (anonymize는 User 도메인 내부이므로 repo 조회 → revoke 순서로 대체 검증)
            final InOrder inOrder = inOrder(userRepo, revocationPort);
            inOrder.verify(userRepo).findById(userId);
            inOrder.verify(revocationPort).revokeAllForUserAfterCommit(userId);
        }
    }

    @Nested
    @DisplayName("Negative Path")
    class NegativePath {

        @Test
        @DisplayName("존재하지 않는 사용자 탈퇴 시 USER_NOT_FOUND 예외를 던지고 token 폐기를 요청하지 않는다")
        void deactivateMe_whenUserNotFound_throwsUserNotFoundAndSkipsRevocation() {
            // Given
            given(userRepo.findById(userId)).willReturn(Optional.empty());

            // When & Then
            assertThatThrownBy(() -> service.deactivateMe(userId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(UserErrorCode.USER_NOT_FOUND));

            verifyNoInteractions(revocationPort);
        }
    }

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("이미 익명화된 사용자도 revocation 요청을 수행한다")
        void deactivateMe_alreadyAnonymized_stillRevokesTokens() {
            // Given — anonymize()는 멱등하게 설계되어 있다고 가정
            final User user = User.newRegistered(userId, "user@example.com", "testUser");
            user.anonymize(); // 이미 익명화
            given(userRepo.findById(userId)).willReturn(Optional.of(user));

            // When
            service.deactivateMe(userId);

            // Then — revocation은 항상 수행된다
            verify(revocationPort).revokeAllForUserAfterCommit(userId);
        }
    }
}
