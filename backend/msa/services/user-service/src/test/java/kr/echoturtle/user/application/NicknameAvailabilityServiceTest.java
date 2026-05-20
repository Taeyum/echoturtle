package kr.echoturtle.user.application;

import java.util.UUID;
import kr.echoturtle.user.domain.NicknamePolicy;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link NicknameAvailabilityService} 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.
 * NicknamePolicy는 실제 구현을 사용하고 UserRepository만 Mock으로 격리한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("NicknameAvailabilityService 유닛 테스트")
class NicknameAvailabilityServiceTest {

    @Mock
    private UserRepository userRepository;

    private NicknameAvailabilityService sut;

    @BeforeEach
    void setUp() {
        this.sut = new NicknameAvailabilityService(new NicknamePolicy(), this.userRepository);
    }

    @Nested
    @DisplayName("isAvailable() — 닉네임 사용 가능 여부 확인")
    class IsAvailable {

        @Test
        @DisplayName("Happy: 형식 유효 + 다른 사용자가 사용하지 않으면 true를 반환한다")
        void happy_validFormat_notDuplicated_returnsTrue() {
            UUID userId = UUID.randomUUID();
            when(userRepository.existsByNicknameAndIdNot("홍길동", userId)).thenReturn(false);

            boolean result = sut.isAvailable(userId, "홍길동");

            assertThat(result).isTrue();
            verify(userRepository).existsByNicknameAndIdNot("홍길동", userId);
        }

        @Test
        @DisplayName("Happy: 앞뒤 공백이 있어도 trim 처리 후 사용 가능하면 true를 반환한다")
        void happy_withWhitespace_normalizedAndAvailable_returnsTrue() {
            UUID userId = UUID.randomUUID();
            when(userRepository.existsByNicknameAndIdNot("거북이", userId)).thenReturn(false);

            boolean result = sut.isAvailable(userId, "  거북이  ");

            assertThat(result).isTrue();
            verify(userRepository).existsByNicknameAndIdNot("거북이", userId);
        }

        @Test
        @DisplayName("Happy: 자기 자신이 현재 사용 중인 닉네임이면 true를 반환한다 (자기 자신 제외 쿼리)")
        void happy_selfNickname_returnsTrue() {
            UUID userId = UUID.randomUUID();
            // existsByNicknameAndIdNot는 자기 자신을 제외하므로 false 반환 → available=true
            when(userRepository.existsByNicknameAndIdNot("내닉네임", userId)).thenReturn(false);

            boolean result = sut.isAvailable(userId, "내닉네임");

            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("Edge: 형식은 유효하나 다른 사용자가 이미 사용 중이면 false를 반환한다")
        void edge_validFormat_duplicated_returnsFalse() {
            UUID userId = UUID.randomUUID();
            when(userRepository.existsByNicknameAndIdNot("홍길동", userId)).thenReturn(true);

            boolean result = sut.isAvailable(userId, "홍길동");

            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("Edge: 형식 위반(1자)이면 Repository 호출 없이 false를 반환한다")
        void edge_invalidFormat_tooShort_returnsFalse() {
            UUID userId = UUID.randomUUID();

            boolean result = sut.isAvailable(userId, "홍");

            assertThat(result).isFalse();
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Edge: 형식 위반(11자)이면 Repository 호출 없이 false를 반환한다")
        void edge_invalidFormat_tooLong_returnsFalse() {
            UUID userId = UUID.randomUUID();

            boolean result = sut.isAvailable(userId, "가나다라마바사아자차카");

            assertThat(result).isFalse();
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Edge: 특수문자 포함 닉네임은 Repository 호출 없이 false를 반환한다")
        void edge_invalidFormat_specialChar_returnsFalse() {
            UUID userId = UUID.randomUUID();

            boolean result = sut.isAvailable(userId, "홍길동@");

            assertThat(result).isFalse();
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Negative: null 닉네임은 normalize 후 형식 위반으로 false를 반환한다")
        void negative_nullNickname_returnsFalse() {
            UUID userId = UUID.randomUUID();

            boolean result = sut.isAvailable(userId, null);

            assertThat(result).isFalse();
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Negative: 빈 문자열 닉네임은 형식 위반으로 false를 반환한다")
        void negative_emptyNickname_returnsFalse() {
            UUID userId = UUID.randomUUID();

            boolean result = sut.isAvailable(userId, "");

            assertThat(result).isFalse();
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Negative: userId가 null이면 NullPointerException을 던진다")
        void negative_nullUserId_throwsNpe() {
            assertThatThrownBy(() -> sut.isAvailable(null, "홍길동"))
                .isInstanceOf(NullPointerException.class);
        }
    }
}
