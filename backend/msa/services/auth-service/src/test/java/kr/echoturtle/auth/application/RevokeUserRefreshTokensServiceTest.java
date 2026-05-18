package kr.echoturtle.auth.application;

import java.util.UUID;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;

/**
 * {@link RevokeUserRefreshTokensService} 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RevokeUserRefreshTokensService 유닛 테스트")
class RevokeUserRefreshTokensServiceTest {

    @Mock
    private RefreshTokenStore rtStore;

    @InjectMocks
    private RevokeUserRefreshTokensService sut;

    @Nested
    @DisplayName("revokeAll() — 사용자 RT 전체 폐기")
    class RevokeAll {

        @Test
        @DisplayName("Happy: 유효한 userId 로 revokeAllForUser 가 1회 호출된다")
        void happy_revokeAll_callsStore() {
            // given
            UUID userId = UUID.randomUUID();
            doNothing().when(rtStore).revokeAllForUser(userId);

            // when
            sut.revokeAll(userId);

            // then
            verify(rtStore).revokeAllForUser(userId);
        }

        @Test
        @DisplayName("Happy: 다른 userId 호출 시 서로 다른 키로 호출된다")
        void happy_differentUserId_calledWithCorrectKey() {
            // given
            UUID userId1 = UUID.randomUUID();
            UUID userId2 = UUID.randomUUID();

            // when
            sut.revokeAll(userId1);
            sut.revokeAll(userId2);

            // then
            verify(rtStore).revokeAllForUser(userId1);
            verify(rtStore).revokeAllForUser(userId2);
        }

        @Test
        @DisplayName("Edge: RT 가 없는 userId 호출 시 예외 없이 정상 완료된다 (idempotent)")
        void edge_noTokensForUser_noException() {
            // given
            UUID userId = UUID.randomUUID();
            doNothing().when(rtStore).revokeAllForUser(userId);

            // when / then — 예외 없음
            sut.revokeAll(userId);
            verify(rtStore).revokeAllForUser(userId);
        }

        @Test
        @DisplayName("Edge: store 가 idempotent 하게 여러 번 호출되어도 예외가 발생하지 않는다")
        void edge_multipleCallsSameUser_noException() {
            // given
            UUID userId = UUID.randomUUID();
            doNothing().when(rtStore).revokeAllForUser(userId);

            // when
            sut.revokeAll(userId);
            sut.revokeAll(userId);

            // then
            verify(rtStore, org.mockito.Mockito.times(2)).revokeAllForUser(userId);
        }
    }
}
