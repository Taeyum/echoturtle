package kr.echoturtle.monolithicapp._samples;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * @DataJpaTest 샘플 — UserRepository 가 작성되면 H2 in-memory(PG 호환 모드)로 슬라이스 테스트한다.
 *
 * <p>설계 근거: docs/05_test-strategy.md §2, §3</p>
 *
 * <ul>
 *   <li>{@code @DataJpaTest} → JPA 레이어만 슬라이스 + 트랜잭션 자동 rollback.</li>
 *   <li>application-test.yml 또는 properties 로 H2 URL 지정.</li>
 *   <li>Flyway 도 함께 동작하도록 Auto-config replace 옵션 사용.</li>
 * </ul>
 *
 * @since 2026-04-22
 */
@Disabled("UserRepository 미생성 상태이므로 샘플로만 보존. 실제 작성 시 @Disabled 제거")
class UserRepositoryDataJpaTestSample {

    /*
     * 실제 코드 예시:
     *
     * @DataJpaTest
     * @AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
     * @TestPropertySource(properties = {
     *     "spring.datasource.url=jdbc:h2:mem:testdb;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
     *     "spring.datasource.driver-class-name=org.h2.Driver",
     *     "spring.jpa.hibernate.ddl-auto=validate",
     *     "spring.flyway.enabled=true"
     * })
     * class UserRepositoryDataJpaTest {
     *
     *     @Autowired private UserRepository userRepository;
     *
     *     @Test
     *     @DisplayName("findByGuestId — 게스트 row 가 존재하면 Optional.of(User) 반환")
     *     void findByGuestId_whenExists_thenReturnsUser() {
     *         // Given
     *         UUID guestId = UUID.randomUUID();
     *         User saved = userRepository.save(User.guest(guestId));
     *
     *         // When
     *         Optional<User> result = userRepository.findByGuestId(guestId);
     *
     *         // Then
     *         assertThat(result).isPresent();
     *         assertThat(result.get().getId()).isEqualTo(saved.getId());
     *         assertThat(result.get().getAccountState()).isEqualTo(AccountState.GUEST);
     *     }
     *
     *     @Test
     *     @DisplayName("UNIQUE(provider, external_id) 위반 시 DataIntegrityViolationException")
     *     void saveOauthLink_whenDuplicate_thenThrows() {
     *         // Given
     *         User u1 = userRepository.save(User.guest(UUID.randomUUID()));
     *         User u2 = userRepository.save(User.guest(UUID.randomUUID()));
     *         oauthLinkRepository.save(OAuthLink.of(u1.getId(), Provider.KAKAO, "ext-1"));
     *
     *         // When/Then
     *         assertThatThrownBy(() -> oauthLinkRepository.save(OAuthLink.of(u2.getId(), Provider.KAKAO, "ext-1")))
     *             .isInstanceOf(DataIntegrityViolationException.class);
     *     }
     * }
     */

    @Test
    @DisplayName("샘플 placeholder — 실제 Repository 작성 시 위 주석 코드를 활성화")
    void placeholder() {
        // intentionally empty
    }
}
