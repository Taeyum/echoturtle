package kr.echoturtle.monolithicapp.user.migration;

import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V10 Flyway 마이그레이션 적용 검증 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 위에서 V1~V10 마이그레이션이 순서대로 적용된 후
 * 아래 두 가지 불변조건이 성립하는지 검증한다.</p>
 *
 * <ul>
 *   <li>V10 적용 후 {@code role = 'RAID_MANAGER'} 행이 {@code 0}건이다.</li>
 *   <li>V10 적용 후 {@code role = 'RAID_MANAGER'} 값으로 INSERT 하면 CHECK 제약 위반 예외가 발생한다.</li>
 * </ul>
 *
 * @since 2026-04-30
 */
@DisplayName("V10 RAID_MANAGER 강등 마이그레이션 검증")
class V10MigrationIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Nested
    @DisplayName("V10 강등 결과 검증")
    class AfterMigration {

        @Test
        @DisplayName("V10 적용 후 RAID_MANAGER role을 가진 행이 존재하지 않는다")
        void noRaidManagerRoleAfterMigration() {
            // Given: V1~V10 Flyway 마이그레이션이 컨텍스트 로드 시 이미 적용되었다

            // When
            final Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE role = 'RAID_MANAGER'",
                    Integer.class
            );

            // Then
            assertThat(count).as("V10 적용 후 RAID_MANAGER role 행은 0건이어야 한다").isZero();
        }

        @Test
        @DisplayName("V10 적용 후 RAID_MANAGER 값으로 INSERT 하면 CHECK 제약 위반이 발생한다")
        void insertRaidManagerRole_violatesCheckConstraint() {
            // Given: REGISTERED 상태의 사용자 행을 RAID_MANAGER role로 INSERT 시도
            final String insertSql = """
                    INSERT INTO users (
                        id, account_state, role, email, nickname,
                        promoted_at, last_active_at, created_at, updated_at
                    ) VALUES (
                        ?::uuid, 'REGISTERED', 'RAID_MANAGER', ?, 'test-nickname',
                        now(), now(), now(), now()
                    )
                    """;

            // When / Then: CHECK 제약(users_role_chk) 위반으로 예외 발생
            assertThatThrownBy(() ->
                    jdbcTemplate.update(
                            insertSql,
                            UUID.randomUUID().toString(),
                            "raid-manager-test-" + Instant.now().toEpochMilli() + "@example.com"
                    )
            ).as("RAID_MANAGER role INSERT는 users_role_chk CHECK 제약을 위반해야 한다")
                    .isInstanceOf(Exception.class)
                    .hasMessageContaining("users_role_chk");
        }
    }

    @Nested
    @DisplayName("허용 역할 값 검증")
    class AllowedRoles {

        @Test
        @DisplayName("USER role로 REGISTERED 사용자를 INSERT 하면 성공한다")
        void insertUserRole_succeeds() {
            // Given
            final UUID userId = UUID.randomUUID();
            final String email = "user-role-test-" + userId + "@example.com";

            // When / Then: 예외 없이 1건 insert 성공
            final int affected = jdbcTemplate.update("""
                            INSERT INTO users (
                                id, account_state, role, email, nickname,
                                promoted_at, last_active_at, created_at, updated_at
                            ) VALUES (
                                ?::uuid, 'REGISTERED', 'USER', ?, 'user-role-test',
                                now(), now(), now(), now()
                            )
                            """,
                    userId.toString(), email
            );
            assertThat(affected).as("USER role INSERT는 1건이 성공해야 한다").isOne();
        }

        @Test
        @DisplayName("ADMIN role로 REGISTERED 사용자를 INSERT 하면 성공한다")
        void insertAdminRole_succeeds() {
            // Given
            final UUID userId = UUID.randomUUID();
            final String email = "admin-role-test-" + userId + "@example.com";

            // When / Then
            final int affected = jdbcTemplate.update("""
                            INSERT INTO users (
                                id, account_state, role, email, nickname,
                                promoted_at, last_active_at, created_at, updated_at
                            ) VALUES (
                                ?::uuid, 'REGISTERED', 'ADMIN', ?, 'admin-role-test',
                                now(), now(), now(), now()
                            )
                            """,
                    userId.toString(), email
            );
            assertThat(affected).as("ADMIN role INSERT는 1건이 성공해야 한다").isOne();
        }

        @Test
        @DisplayName("SUPER_ADMIN role로 REGISTERED 사용자를 INSERT 하면 성공한다")
        void insertSuperAdminRole_succeeds() {
            // Given
            final UUID userId = UUID.randomUUID();
            final String email = "super-admin-role-test-" + userId + "@example.com";

            // When / Then
            final int affected = jdbcTemplate.update("""
                            INSERT INTO users (
                                id, account_state, role, email, nickname,
                                promoted_at, last_active_at, created_at, updated_at
                            ) VALUES (
                                ?::uuid, 'REGISTERED', 'SUPER_ADMIN', ?, 'super-admin-role-test',
                                now(), now(), now(), now()
                            )
                            """,
                    userId.toString(), email
            );
            assertThat(affected).as("SUPER_ADMIN role INSERT는 1건이 성공해야 한다").isOne();
        }
    }
}
