package kr.echoturtle.monolithicapp.user.infrastructure;

import kr.echoturtle.monolithicapp.JpaConfig;
import kr.echoturtle.monolithicapp.user.domain.AccountState;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link UserRepository} JPA 레이어 Slice 테스트.
 *
 * <p>H2 in-memory (PostgreSQL 모드, {@code test-slice} 프로파일) 기반으로 JPA 레이어만 슬라이스하여
 * 빠른 피드백 루프를 제공한다. Flyway 는 비활성화되고 JPA ddl-auto: create-drop 으로 스키마를 생성한다.</p>
 *
 * <p>PostgreSQL 특정 기능(JSONB, partial unique index 등)은 {@code AbstractIntegrationTest} 기반
 * Testcontainers 테스트에서 검증한다.</p>
 *
 * @since 2026-04-25
 */
@DataJpaTest
@ActiveProfiles({"test", "test-slice"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
class UserRepositorySliceTest {

    @Autowired
    private UserRepository userRepository;

    @Nested
    @DisplayName("findByGuestId")
    class FindByGuestId {

        @Test
        @DisplayName("게스트 유저 저장 후 guestId 로 조회하면 Optional.of(User) 를 반환한다")
        void findByGuestId_whenExists_returnsUser() {
            // Given
            final UUID id = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final User guest = User.newGuest(id, guestId);
            userRepository.save(guest);

            // When
            final Optional<User> found = userRepository.findByGuestId(guestId);

            // Then
            assertThat(found).isPresent();
            assertThat(found.get().getId()).isEqualTo(id);
            assertThat(found.get().getAccountState()).isEqualTo(AccountState.GUEST);
            assertThat(found.get().getGuestId()).isEqualTo(guestId);
        }

        @Test
        @DisplayName("존재하지 않는 guestId 로 조회하면 Optional.empty() 를 반환한다")
        void findByGuestId_whenNotExists_returnsEmpty() {
            // Given
            final UUID nonExistentGuestId = UUID.randomUUID();

            // When
            final Optional<User> found = userRepository.findByGuestId(nonExistentGuestId);

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("findByEmail")
    class FindByEmail {

        @Test
        @DisplayName("등록 회원 저장 후 이메일로 조회하면 해당 User 를 반환한다")
        void findByEmail_whenExists_returnsUser() {
            // Given
            final UUID id = UUID.randomUUID();
            final String email = "test@example.com";
            final User registered = User.newRegistered(id, email, "테스터");
            userRepository.save(registered);

            // When
            final Optional<User> found = userRepository.findByEmail(email);

            // Then
            assertThat(found).isPresent();
            assertThat(found.get().getId()).isEqualTo(id);
            assertThat(found.get().getAccountState()).isEqualTo(AccountState.REGISTERED);
        }
    }
}
