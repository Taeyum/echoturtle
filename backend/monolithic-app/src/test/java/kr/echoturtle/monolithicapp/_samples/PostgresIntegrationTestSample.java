package kr.echoturtle.monolithicapp._samples;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Testcontainers 기반 통합 테스트 샘플.
 *
 * <p>설계 근거: docs/05_test-strategy.md §1, §2.3</p>
 *
 * <ul>
 *   <li>H2 의 한계(JSONB, ON CONFLICT, advisory lock) 가 있는 경우 사용.</li>
 *   <li>{@code @Testcontainers} + {@code PostgreSQLContainer} 로 컨테이너 lifecycle 관리.</li>
 *   <li>실행 시간 trade-off: 단일 테스트당 +3~5초 boot 비용 → CI 에서만 실행 권장.</li>
 * </ul>
 *
 * @since 2026-04-22
 */
@Disabled("Testcontainers 의존성/Docker 필요. 실제 Repository 작성 시 활성화")
class PostgresIntegrationTestSample {

    /*
     * 실제 코드 예시:
     *
     * @SpringBootTest
     * @Testcontainers
     * @ActiveProfiles("test")
     * class ParticipationFlowIntegrationTest {
     *
     *     @Container
     *     static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
     *         .withDatabaseName("test")
     *         .withUsername("test")
     *         .withPassword("test")
     *         .withReuse(true);
     *
     *     @DynamicPropertySource
     *     static void overrideProps(DynamicPropertyRegistry r) {
     *         r.add("spring.datasource.url", postgres::getJdbcUrl);
     *         r.add("spring.datasource.username", postgres::getUsername);
     *         r.add("spring.datasource.password", postgres::getPassword);
     *         r.add("spring.flyway.enabled", () -> "true");
     *     }
     *
     *     @Autowired private ParticipationService participationService;
     *     @Autowired private UserService userService;
     *     @Autowired private RaidRepository raidRepository;
     *
     *     @Test
     *     @DisplayName("동일 유저가 같은 raid에 두 번 신청하면 ENG_PART_001 (UNIQUE 제약)")
     *     void participate_whenDuplicate_thenThrowsBusinessException() {
     *         // Given
     *         Raid raid = raidRepository.save(Raid.official(...));
     *         UUID userId = userService.createGuest(new GuestProvisionCommand(null)).id();
     *
     *         participationService.apply(raid.getId(), userId, AccountState.GUEST);
     *
     *         // When/Then
     *         assertThatThrownBy(() -> participationService.apply(raid.getId(), userId, AccountState.GUEST))
     *             .isInstanceOf(BusinessException.class)
     *             .hasFieldOrPropertyWithValue("code", "ENG_PART_001");
     *     }
     * }
     */

    @Test
    @DisplayName("샘플 placeholder — Repository/Service 작성 시 위 주석 코드를 활성화")
    void placeholder() {
        // intentionally empty
    }
}
