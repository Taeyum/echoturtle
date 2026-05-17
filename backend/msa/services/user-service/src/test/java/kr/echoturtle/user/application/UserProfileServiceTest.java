package kr.echoturtle.user.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.api.dto.ProfileUpdateRequest;
import kr.echoturtle.user.api.dto.ProfileUpdateResponse;
import kr.echoturtle.user.domain.NicknamePolicy;
import kr.echoturtle.user.domain.User;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UserProfileService} 유닛 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 분배.</p>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UserProfileService 유닛 테스트")
class UserProfileServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private OutboxPublisher outboxPublisher;

    private UserProfileService sut;

    @BeforeEach
    void setUp() {
        // NicknamePolicy는 순수 도메인 로직(외부 의존 없음) — 실제 인스턴스 사용
        // Outbox 발행에 필요한 UuidV7Generator/OutboxPublisher는 Mock, Clock 은 고정 시각
        final Clock fixedClock = Clock.fixed(Instant.parse("2026-05-17T00:00:00Z"), ZoneOffset.UTC);
        this.sut = new UserProfileService(
                this.userRepository,
                new NicknamePolicy(),
                this.uuidV7Generator,
                this.outboxPublisher,
                fixedClock
        );
        // Outbox 발행 경로에서 호출되는 UuidV7Generator.next() 의 default Mock 반환값 stub
        // — 일부 negative test 는 발행에 진입하지 않으므로 lenient 사용
        lenient().when(this.uuidV7Generator.next()).thenReturn(UUID.randomUUID());
    }

    private User registeredUser(UUID userId) {
        User user = User.newGuest(userId, userId);
        user.promote("user@example.com", "기존닉네임");
        return user;
    }

    @Nested
    @DisplayName("updateMyProfile() — 닉네임만 변경")
    class UpdateNickname {

        @Test
        @DisplayName("Happy: 유효한 닉네임으로 변경하면 200 응답에 변경된 닉네임이 반환된다")
        void happy_유효한닉네임_변경_성공() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
            when(userRepository.existsByNicknameAndIdNot("새닉네임", userId)).thenReturn(false);

            ProfileUpdateRequest request = new ProfileUpdateRequest("새닉네임", null);

            // when
            ProfileUpdateResponse response = sut.updateMyProfile(userId, request);

            // then
            assertThat(response.id()).isEqualTo(userId);
            assertThat(response.nickname()).isEqualTo("새닉네임");
        }

        @Test
        @DisplayName("Happy: 자기 자신의 현재 닉네임으로 재설정해도 성공한다 (existsByNicknameAndIdNot = false)")
        void happy_자기닉네임_재설정_성공() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
            when(userRepository.existsByNicknameAndIdNot("기존닉네임", userId)).thenReturn(false);

            ProfileUpdateRequest request = new ProfileUpdateRequest("기존닉네임", null);

            // when
            ProfileUpdateResponse response = sut.updateMyProfile(userId, request);

            // then
            assertThat(response.nickname()).isEqualTo("기존닉네임");
        }

        @Test
        @DisplayName("Edge: 닉네임 앞뒤 공백이 있으면 trim 후 저장된다")
        void edge_앞뒤공백_닉네임_trim_저장() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
            when(userRepository.existsByNicknameAndIdNot("새닉네임", userId)).thenReturn(false);

            ProfileUpdateRequest request = new ProfileUpdateRequest("  새닉네임  ", null);

            // when
            ProfileUpdateResponse response = sut.updateMyProfile(userId, request);

            // then
            assertThat(response.nickname()).isEqualTo("새닉네임");
        }

        @Test
        @DisplayName("Edge: 닉네임이 null이면 기존 닉네임이 유지된다")
        void edge_닉네임_null_기존값_유지() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

            ProfileUpdateRequest request = new ProfileUpdateRequest(null, null);

            // when
            ProfileUpdateResponse response = sut.updateMyProfile(userId, request);

            // then
            assertThat(response.nickname()).isEqualTo("기존닉네임");
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Negative: 형식 위반 닉네임(특수문자)이면 NICKNAME_INVALID_FORMAT 예외를 던진다")
        void negative_형식위반_닉네임_예외() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

            ProfileUpdateRequest request = new ProfileUpdateRequest("invalid!!닉", null);

            // when / then
            assertThatThrownBy(() -> sut.updateMyProfile(userId, request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.NICKNAME_INVALID_FORMAT));
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Negative: 1자 닉네임(길이 미달)이면 NICKNAME_INVALID_FORMAT 예외를 던진다")
        void negative_길이미달_닉네임_예외() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

            ProfileUpdateRequest request = new ProfileUpdateRequest("가", null);

            // when / then
            assertThatThrownBy(() -> sut.updateMyProfile(userId, request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.NICKNAME_INVALID_FORMAT));
        }

        @Test
        @DisplayName("Negative: 다른 사용자가 사용 중인 닉네임이면 NICKNAME_DUPLICATED 예외를 던진다")
        void negative_닉네임_중복_예외() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
            when(userRepository.existsByNicknameAndIdNot("중복닉네임", userId)).thenReturn(true);

            ProfileUpdateRequest request = new ProfileUpdateRequest("중복닉네임", null);

            // when / then
            assertThatThrownBy(() -> sut.updateMyProfile(userId, request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.NICKNAME_DUPLICATED));
        }
    }

    @Nested
    @DisplayName("updateMyProfile() — profileImageUrl 변경")
    class UpdateProfileImage {

        @Test
        @DisplayName("Happy: profileImageUrl만 변경하면 기존 닉네임을 유지하고 URL이 반영된다")
        void happy_프로필이미지_변경_닉네임_유지() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));

            ProfileUpdateRequest request = new ProfileUpdateRequest(null, "https://example.com/img.png");

            // when
            ProfileUpdateResponse response = sut.updateMyProfile(userId, request);

            // then
            assertThat(response.profileImageUrl()).isEqualTo("https://example.com/img.png");
            assertThat(response.nickname()).isEqualTo("기존닉네임");
            verify(userRepository, never()).existsByNicknameAndIdNot(any(), any());
        }

        @Test
        @DisplayName("Edge: nickname과 profileImageUrl 모두 non-null이면 두 필드 모두 반영된다")
        void edge_닉네임과이미지_동시변경() {
            // given
            UUID userId = UUID.randomUUID();
            User user = registeredUser(userId);
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.of(user));
            when(userRepository.existsByNicknameAndIdNot("새닉네임", userId)).thenReturn(false);

            ProfileUpdateRequest request = new ProfileUpdateRequest("새닉네임", "https://example.com/new.jpg");

            // when
            ProfileUpdateResponse response = sut.updateMyProfile(userId, request);

            // then
            assertThat(response.nickname()).isEqualTo("새닉네임");
            assertThat(response.profileImageUrl()).isEqualTo("https://example.com/new.jpg");
        }
    }

    @Nested
    @DisplayName("updateMyProfile() — 사용자 미존재")
    class UpdateProfileUserNotFound {

        @Test
        @DisplayName("Negative: 사용자가 존재하지 않으면 USER_NOT_FOUND 예외를 던진다")
        void negative_사용자미존재_예외() {
            // given
            UUID userId = UUID.randomUUID();
            when(userRepository.findByIdForUpdate(userId)).thenReturn(Optional.empty());

            ProfileUpdateRequest request = new ProfileUpdateRequest("새닉네임", null);

            // when / then
            assertThatThrownBy(() -> sut.updateMyProfile(userId, request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                    .isEqualTo(UserErrorCode.USER_NOT_FOUND));
        }

        @Test
        @DisplayName("Negative: userId가 null이면 NullPointerException을 던진다")
        void negative_userId_null_예외() {
            ProfileUpdateRequest request = new ProfileUpdateRequest("닉네임", null);

            assertThatThrownBy(() -> sut.updateMyProfile(null, request))
                .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Negative: request가 null이면 NullPointerException을 던진다")
        void negative_request_null_예외() {
            assertThatThrownBy(() -> sut.updateMyProfile(UUID.randomUUID(), null))
                .isInstanceOf(NullPointerException.class);
        }
    }
}
