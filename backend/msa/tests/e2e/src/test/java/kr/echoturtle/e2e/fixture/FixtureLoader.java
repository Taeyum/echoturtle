package kr.echoturtle.e2e.fixture;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * E2E 시나리오에서 사용할 5 종 actor 의 JWT 세션을 발급하는 fixture 로더.
 *
 * <p>auth-service {@code /internal/test-fixture/auth/login} 에 직접 요청하여
 * {@code AUTH_SESSION} HttpOnly 쿠키 값을 추출한다.
 * auth-service 가 {@code auth.test-fixture.enabled: true} + {@code local} profile 로
 * 기동된 상태에서만 정상 동작한다.</p>
 *
 * <p>5 actor 정의:
 * <ul>
 *   <li>{@code admin} — UUID {@code 00000000-0000-0000-0000-000000000001}, role {@code HOST}</li>
 *   <li>{@code participant} — UUID {@code 00000000-0000-0000-0000-000000000002}, role {@code PARTICIPANT}
 *       (Mr227ScheduledAutoCancelTest 의 participant1 에 해당)</li>
 *   <li>{@code participant2} — UUID {@code 00000000-0000-0000-0000-000000000005}, role {@code PARTICIPANT}
 *       (notification fan-out 2명 검증 시나리오의 두 번째 참여자)</li>
 *   <li>{@code outsider} — UUID {@code 00000000-0000-0000-0000-000000000003}, role {@code OUTSIDER}</li>
 *   <li>{@code guest} — UUID {@code 00000000-0000-0000-0000-000000000004}, role {@code OUTSIDER}
 *       (인증 O / 레이드 참여 X 시나리오. 완전 익명은 {@link kr.echoturtle.e2e.client.E2EClient#logout()} 후 cookie 미보유 흐름으로 표현한다)</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-15
 */
public class FixtureLoader {

    /** admin actor — HOST role */
    public static final String ACTOR_ADMIN = "admin";
    /** participant actor — PARTICIPANT role (participant1 역할) */
    public static final String ACTOR_PARTICIPANT = "participant";
    /**
     * participant2 actor — PARTICIPANT role.
     *
     * <p>notification fan-out 다중 수신자 검증 시나리오(Mr227ScheduledAutoCancelTest 등)에서
     * 두 번째 참여자로 사용한다.
     * UUID: {@code 00000000-0000-0000-0000-000000000005}</p>
     */
    public static final String ACTOR_PARTICIPANT2 = "participant2";
    /** outsider actor — OUTSIDER role */
    public static final String ACTOR_OUTSIDER = "outsider";
    /** guest actor — OUTSIDER role (인증 O / 레이드 미참여. auth-service 허용 role: HOST|PARTICIPANT|OUTSIDER) */
    public static final String ACTOR_GUEST = "guest";

    private static final Map<String, ActorDefinition> ACTOR_DEFINITIONS = Map.of(
            ACTOR_ADMIN,         new ActorDefinition(UUID.fromString("00000000-0000-0000-0000-000000000001"), "HOST"),
            ACTOR_PARTICIPANT,   new ActorDefinition(UUID.fromString("00000000-0000-0000-0000-000000000002"), "PARTICIPANT"),
            ACTOR_PARTICIPANT2,  new ActorDefinition(UUID.fromString("00000000-0000-0000-0000-000000000005"), "PARTICIPANT"),
            ACTOR_OUTSIDER,      new ActorDefinition(UUID.fromString("00000000-0000-0000-0000-000000000003"), "OUTSIDER"),
            ACTOR_GUEST,         new ActorDefinition(UUID.fromString("00000000-0000-0000-0000-000000000004"), "OUTSIDER")
    );

    private static final String LOGIN_FIXTURE_PATH = "/internal/test-fixture/auth/login";
    private static final String AUTH_SESSION_COOKIE_PREFIX = "AUTH_SESSION=";

    private final RestClient restClient;

    /**
     * auth-service base URL 로 FixtureLoader 를 생성한다.
     *
     * @param authServiceBaseUrl auth-service base URL (예: {@code http://localhost:8081})
     * @since 2026-05-15
     */
    public FixtureLoader(final String authServiceBaseUrl) {
        Objects.requireNonNull(authServiceBaseUrl, "authServiceBaseUrl must not be null");
        this.restClient = RestClient.builder()
                .baseUrl(authServiceBaseUrl)
                .build();
    }

    /**
     * actorKey 에 해당하는 actor 의 JWT 세션을 발급한다.
     *
     * <p>지원 actorKey: {@code admin}, {@code participant}, {@code participant2}, {@code outsider}, {@code guest}.
     * 알 수 없는 actorKey 이면 {@link IllegalArgumentException} 을 발생시킨다.</p>
     *
     * @param actorKey actor 식별 키 (ACTOR_* 상수 사용 권장)
     * @return 발급된 {@link Actor} — userId + AUTH_SESSION 쿠키 값
     * @throws IllegalArgumentException  actorKey 가 정의되지 않은 경우
     * @throws IllegalStateException     auth-service 가 2xx 응답하지 않거나 AUTH_SESSION 쿠키가 없는 경우
     * @since 2026-05-15
     */
    public Actor loginFixture(final String actorKey) {
        Objects.requireNonNull(actorKey, "actorKey must not be null");
        final ActorDefinition definition = ACTOR_DEFINITIONS.get(actorKey);
        if (definition == null) {
            throw new IllegalArgumentException("알 수 없는 actorKey: " + actorKey
                    + ". 지원 목록: " + ACTOR_DEFINITIONS.keySet());
        }

        final Map<String, String> body = Map.of(
                "userId", definition.userId().toString(),
                "role", definition.role()
        );

        final ResponseEntity<Map> response = this.restClient.post()
                .uri(LOGIN_FIXTURE_PATH)
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .body(body)
                .retrieve()
                .toEntity(Map.class);

        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new IllegalStateException("test-fixture login 실패. status=" + response.getStatusCode()
                    + ". auth-service 의 auth.test-fixture.enabled=true 와 local profile 활성 여부를 확인하세요.");
        }

        final String cookieValue = extractAuthSessionCookie(response.getHeaders());
        return new Actor(definition.userId(), actorKey, cookieValue);
    }

    private String extractAuthSessionCookie(final HttpHeaders headers) {
        final List<String> setCookies = headers.get(HttpHeaders.SET_COOKIE);
        if (setCookies == null || setCookies.isEmpty()) {
            throw new IllegalStateException("AUTH_SESSION Set-Cookie 가 응답에 없습니다. "
                    + "auth-service test-fixture 활성 여부를 확인하세요.");
        }

        return setCookies.stream()
                .filter(c -> c.startsWith(AUTH_SESSION_COOKIE_PREFIX))
                .map(c -> c.split(";")[0].substring(AUTH_SESSION_COOKIE_PREFIX.length()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "AUTH_SESSION 쿠키를 찾을 수 없습니다. Set-Cookie: " + setCookies));
    }

    /**
     * E2E 시나리오에서 사용하는 actor 정보를 나타내는 record.
     *
     * @param userId          actor 의 UUID
     * @param actorKey        actor 식별 키 (ACTOR_* 상수값)
     * @param authCookieValue AUTH_SESSION 쿠키 값 (쿠키 헤더 직접 주입용)
     * @since 2026-05-15
     */
    public record Actor(UUID userId, String actorKey, String authCookieValue) {

        /**
         * Cookie 헤더에 주입할 형식으로 AUTH_SESSION 쿠키를 반환한다.
         *
         * @return {@code AUTH_SESSION=<value>} 형식 문자열
         * @since 2026-05-15
         */
        public String cookieHeader() {
            return AUTH_SESSION_COOKIE_PREFIX + this.authCookieValue;
        }
    }

    /**
     * actor 정의 (userId + role) 를 나타내는 내부 record.
     *
     * @param userId actor 의 UUID
     * @param role   auth-service fixture 요청에 사용할 role 문자열
     * @since 2026-05-15
     */
    private record ActorDefinition(UUID userId, String role) {}
}
