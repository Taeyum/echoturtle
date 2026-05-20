package kr.echoturtle.e2e.config;

import java.util.Map;

/**
 * E2E 테스트 환경 설정 단일 진입점.
 *
 * <p>환경 변수를 읽어 각 서비스 URL 과 DB 접속 정보를 제공한다.
 * Spring ApplicationContext 없이 plain JUnit 5 환경에서 동작하며,
 * 환경 변수가 없으면 docker-compose.local.yml 기준 기본값을 사용한다.</p>
 *
 * <p>기본값 기준:
 * <ul>
 *   <li>PostgreSQL 호스트: {@code localhost:15432} (MSA_POSTGRES_PORT 기본값)</li>
 *   <li>DB 명: {@code turtle}</li>
 *   <li>engagement schema user: {@code engagement_user} / {@code local} (pg-init/00-init.sql)</li>
 *   <li>user_core schema user: {@code user_user} / {@code local} (pg-init/00-init.sql)</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-15
 */
public final class E2EConfig {

    private static final Map<String, String> ENV = System.getenv();

    private E2EConfig() {}

    // ─────────────────────────────────────────────────────────────────────────
    // 서비스 URL
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Gateway(Spring Cloud Gateway) base URL 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_GATEWAY_URL}. 기본값: {@code http://localhost:8080}</p>
     *
     * @return Gateway base URL
     * @since 2026-05-15
     */
    public static String gatewayBaseUrl() {
        return ENV.getOrDefault("E2E_GATEWAY_URL", "http://localhost:8080");
    }

    /**
     * auth-service base URL 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_AUTH_SERVICE_URL}. 기본값: {@code http://localhost:8081}</p>
     *
     * @return auth-service base URL
     * @since 2026-05-15
     */
    public static String authServiceBaseUrl() {
        return ENV.getOrDefault("E2E_AUTH_SERVICE_URL", "http://localhost:8081");
    }

    /**
     * engagement-service base URL 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_ENGAGEMENT_SERVICE_URL}. 기본값: {@code http://localhost:8087}</p>
     *
     * @return engagement-service base URL
     * @since 2026-05-15
     */
    public static String engagementServiceBaseUrl() {
        return ENV.getOrDefault("E2E_ENGAGEMENT_SERVICE_URL", "http://localhost:8087");
    }

    /**
     * chat-media-service base URL 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_CHAT_MEDIA_SERVICE_URL}. 기본값: {@code http://localhost:8088}</p>
     *
     * @return chat-media-service base URL
     * @since 2026-05-15
     */
    public static String chatMediaServiceBaseUrl() {
        return ENV.getOrDefault("E2E_CHAT_MEDIA_SERVICE_URL", "http://localhost:8088");
    }

    /**
     * robot-collection-service base URL 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_RCOLL_SERVICE_URL}. 기본값: {@code http://localhost:8089}</p>
     *
     * @return robot-collection-service base URL
     * @since 2026-05-15
     */
    public static String robotCollectionServiceBaseUrl() {
        return ENV.getOrDefault("E2E_RCOLL_SERVICE_URL", "http://localhost:8089");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // engagement DB (RaidTestFixture / OutboxQuery)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * engagement schema JDBC URL 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_ENGAGEMENT_DB_URL}.
     * 기본값: {@code jdbc:postgresql://localhost:15432/turtle?currentSchema=engagement}
     * (docker-compose.local.yml MSA_POSTGRES_PORT=15432, DB=turtle, pg-init/00-init.sql schema=engagement)</p>
     *
     * @return engagement schema JDBC URL
     * @since 2026-05-15
     */
    public static String engagementDbUrl() {
        return ENV.getOrDefault(
                "E2E_ENGAGEMENT_DB_URL",
                "jdbc:postgresql://localhost:15432/turtle?currentSchema=engagement"
        );
    }

    /**
     * engagement schema DB 접속 username 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_ENGAGEMENT_DB_USERNAME}.
     * 기본값: {@code engagement_user} (pg-init/00-init.sql 정의)</p>
     *
     * @return engagement schema username
     * @since 2026-05-15
     */
    public static String engagementDbUsername() {
        return ENV.getOrDefault("E2E_ENGAGEMENT_DB_USERNAME", "engagement_user");
    }

    /**
     * engagement schema DB 접속 password 를 반환한다.
     *
     * <p>환경 변수: {@code E2E_ENGAGEMENT_DB_PASSWORD}.
     * 기본값: {@code local} (pg-init/00-init.sql 정의)</p>
     *
     * @return engagement schema password
     * @since 2026-05-15
     */
    public static String engagementDbPassword() {
        return ENV.getOrDefault("E2E_ENGAGEMENT_DB_PASSWORD", "local");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // user_core DB (NotificationQuery)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * user_core schema JDBC URL 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_USER_CORE_DB_URL}.
     * 기본값: {@code jdbc:postgresql://localhost:15432/turtle?currentSchema=user_core}
     * (pg-init/00-init.sql schema=user_core)</p>
     *
     * @return user_core schema JDBC URL
     * @since 2026-05-15
     */
    public static String userCoreDbUrl() {
        return ENV.getOrDefault(
                "E2E_USER_CORE_DB_URL",
                "jdbc:postgresql://localhost:15432/turtle?currentSchema=user_core"
        );
    }

    /**
     * user_core schema DB 접속 username 을 반환한다.
     *
     * <p>환경 변수: {@code E2E_USER_CORE_DB_USERNAME}.
     * 기본값: {@code user_user} (pg-init/00-init.sql 정의)</p>
     *
     * @return user_core schema username
     * @since 2026-05-15
     */
    public static String userCoreDbUsername() {
        return ENV.getOrDefault("E2E_USER_CORE_DB_USERNAME", "user_user");
    }

    /**
     * user_core schema DB 접속 password 를 반환한다.
     *
     * <p>환경 변수: {@code E2E_USER_CORE_DB_PASSWORD}.
     * 기본값: {@code local} (pg-init/00-init.sql 정의)</p>
     *
     * @return user_core schema password
     * @since 2026-05-15
     */
    public static String userCoreDbPassword() {
        return ENV.getOrDefault("E2E_USER_CORE_DB_PASSWORD", "local");
    }
}
