package kr.echoturtle.e2e.fixture;

import kr.echoturtle.e2e.config.E2EConfig;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Objects;
import java.util.UUID;

/**
 * user_core schema {@code users} 테이블에 테스트용 사용자 row 를 직접 INSERT/DELETE 하는 fixture helper.
 *
 * <p>E2E 시나리오에서 engagement-service 가 발행하는 이벤트를 user-service 가 소비하여
 * {@code user_core.notifications} 에 알림을 저장할 때, {@code notifications.recipient_id} 의
 * FK({@code user_core.users.id}) 위반을 방지하기 위해 사전에 users row 를 보장한다.</p>
 *
 * <p>스키마 기준: user-service {@code V001__init_schema.sql}.
 * NOT NULL 컬럼: {@code id, account_state(DEFAULT 'GUEST'), role(DEFAULT 'USER'),
 * version(DEFAULT 0), created_at(DEFAULT now()), updated_at(DEFAULT now())}.
 * nickname 은 NULL 허용이므로 INSERT 대상에서 제외한다.</p>
 *
 * <p>{@code ON CONFLICT DO NOTHING} 를 사용하므로 호출 순서와 관계없이 멱등하게 동작한다.
 * cleanup 시에는 FK 종속 테이블(notifications, notification_preferences)을 먼저 삭제한 뒤
 * users row 를 삭제해야 한다. 단, {@code user_core.notifications} 는 {@code ON DELETE CASCADE}
 * 가 설정되어 있어 users 삭제 시 자동으로 삭제된다.</p>
 *
 * @since 2026-05-15
 */
public class UserCoreTestFixture {

    private static final String INSERT_USER_SQL = """
            INSERT INTO user_core.users (id, account_state, role, nickname, version, created_at, updated_at)
            VALUES (?::uuid, 'REGISTERED', 'USER', ?, 0, now(), now())
            ON CONFLICT (id) DO NOTHING
            """;

    private static final String DELETE_USER_SQL =
            "DELETE FROM user_core.users WHERE id = ?::uuid";

    private final JdbcTemplate jdbcTemplate;

    /**
     * {@link E2EConfig} 기본값을 사용하여 user_core DB 에 연결된 {@link JdbcTemplate} 으로
     * UserCoreTestFixture 를 생성한다.
     *
     * <p>Spring ApplicationContext 없이 plain JUnit 5 환경에서 동작한다.
     * 환경 변수 {@code E2E_USER_CORE_DB_URL / E2E_USER_CORE_DB_USERNAME / E2E_USER_CORE_DB_PASSWORD}
     * 가 없으면 docker-compose.local.yml 기준 기본값을 사용한다.</p>
     *
     * @since 2026-05-15
     */
    public UserCoreTestFixture() {
        this.jdbcTemplate = buildJdbcTemplate(
                E2EConfig.userCoreDbUrl(),
                E2EConfig.userCoreDbUsername(),
                E2EConfig.userCoreDbPassword());
    }

    /**
     * 지정한 DataSource 로 UserCoreTestFixture 를 생성한다.
     *
     * <p>기존 DataSource 를 재사용하여 불필요한 커넥션 풀 생성을 방지할 때 사용한다.</p>
     *
     * @param jdbcTemplate user_core schema 에 쓰기 권한이 있는 JdbcTemplate
     * @since 2026-05-15
     */
    public UserCoreTestFixture(final JdbcTemplate jdbcTemplate) {
        Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * {@code user_core.users} 에 사용자 row 를 INSERT 한다.
     *
     * <p>이미 동일 id 가 존재하면 {@code ON CONFLICT DO NOTHING} 으로 silent skip 한다.
     * {@code account_state = 'REGISTERED'}, {@code role = 'USER'} 로 고정 삽입한다.
     * notification FK 위반 방지가 목적이므로 상태 값은 테스트에 영향을 주지 않는다.</p>
     *
     * @param userId   삽입할 사용자 UUID (users.id PK)
     * @param nickname 사용자 닉네임 (nullable — 테스트 식별용 임의 문자열 전달 가능)
     * @since 2026-05-15
     */
    public void seedRegisteredUser(final UUID userId, final String nickname) {
        Objects.requireNonNull(userId, "userId must not be null");
        this.jdbcTemplate.update(INSERT_USER_SQL, userId.toString(), nickname);
    }

    /**
     * {@code user_core.users} 에서 사용자 row 를 삭제한다.
     *
     * <p>{@code notifications}, {@code notification_preferences} 는 {@code ON DELETE CASCADE}
     * 로 연결되어 있어 users 삭제 시 자동으로 함께 삭제된다.
     * E2E 시나리오 cleanup 시 FK 종속 cleanup 을 별도로 수행하지 않아도 된다.</p>
     *
     * <p><b>cleanup 순서 권장</b>: 이 메서드는 cascade 를 활용하므로 notification cleanup 전에
     * 호출해도 무방하다. 단, engagement DB 의 participation / outbox cleanup 은 별도로 수행해야 한다.</p>
     *
     * @param userId 삭제할 사용자 UUID
     * @since 2026-05-15
     */
    public void deleteRegisteredUser(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        this.jdbcTemplate.update(DELETE_USER_SQL, userId.toString());
    }

    private static JdbcTemplate buildJdbcTemplate(
            final String url,
            final String username,
            final String password) {
        final DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        return new JdbcTemplate(dataSource);
    }
}
