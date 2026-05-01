package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import io.restassured.http.ContentType;
import kr.echoturtle.monolithicapp._support.AbstractRestAssuredIntegrationTest;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.domain.UserRole;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;

/**
 * {@link kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter} 가
 * JWT claim 의 role 을 {@code ROLE_{role}} 형식의 {@link org.springframework.security.core.GrantedAuthority} 로
 * SecurityContext 에 주입하는지 검증하는 통합 테스트.
 *
 * @since 2026-04-30
 */
@DisplayName("JwtAuthFilter → SecurityContext ROLE 주입 통합 테스트")
class JwtAuthFilterRoleAuthorityIT extends AbstractRestAssuredIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtTokenIssuer jwtTokenIssuer;

    @Nested
    @DisplayName("SUPER_ADMIN role JWT 로 보호된 admin endpoint 접근")
    class SuperAdminAccess {

        @Test
        @DisplayName("SUPER_ADMIN JWT 로 admin 검색 API 호출 시 200")
        void superAdminCanCallAdminSearch() {
            final UUID requesterId = UUID.randomUUID();
            final String targetEmail = "target-" + UUID.randomUUID() + "@example.com";
            saveRegisteredUser(requesterId, "requester-" + UUID.randomUUID() + "@example.com", UserRole.SUPER_ADMIN);
            final User target = saveRegisteredUser(UUID.randomUUID(), targetEmail, UserRole.USER);
            final String token = jwtTokenIssuer.issueAccess(requesterId, "SUPER_ADMIN", "REGISTERED", null);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("email", targetEmail)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/admin/users/search")
            .then()
                    .statusCode(200)
                    .body("id", is(target.getId().toString()))
                    .body("email", is(targetEmail))
                    .body("currentRole", is("USER"))
                    .body("availableRoles", containsInAnyOrder("ADMIN", "SUPER_ADMIN"));
        }

        @Test
        @DisplayName("JWT claim 은 SUPER_ADMIN 이지만 DB 현재 role 이 USER 이면 403")
        void staleSuperAdminClaimDeniedByCurrentDbRole() {
            final UUID requesterId = UUID.randomUUID();
            final String targetEmail = "target-" + UUID.randomUUID() + "@example.com";
            saveRegisteredUser(requesterId, "stale-requester-" + UUID.randomUUID() + "@example.com", UserRole.USER);
            saveRegisteredUser(UUID.randomUUID(), targetEmail, UserRole.USER);
            final String token = jwtTokenIssuer.issueAccess(requesterId, "SUPER_ADMIN", "REGISTERED", null);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("email", targetEmail)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/admin/users/search")
            .then()
                    .statusCode(403);
        }
    }

    @Nested
    @DisplayName("하위 role JWT 로 보호된 admin endpoint 접근")
    class InsufficientRoleAccess {

        @Test
        @DisplayName("ADMIN JWT 로 admin 검색 API 호출 시 403")
        void adminCannotCallAdminSearch() {
            final UUID requesterId = UUID.randomUUID();
            saveRegisteredUser(requesterId, "admin-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
            final String token = jwtTokenIssuer.issueAccess(requesterId, "ADMIN", "REGISTERED", null);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("email", "target@example.com")
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/admin/users/search")
            .then()
                    .statusCode(403);
        }

        @Test
        @DisplayName("USER JWT 로 admin 검색 API 호출 시 403")
        void userCannotCallAdminSearch() {
            final UUID requesterId = UUID.randomUUID();
            saveRegisteredUser(requesterId, "user-" + UUID.randomUUID() + "@example.com", UserRole.USER);
            final String token = jwtTokenIssuer.issueAccess(requesterId, "USER", "REGISTERED", null);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("email", "target@example.com")
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/admin/users/search")
            .then()
                    .statusCode(403);
        }

        @Test
        @DisplayName("인증 없이 admin 검색 API 호출 시 401")
        void unauthenticatedCannotCallAdminSearch() {
            given()
                    .queryParam("email", "target@example.com")
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/admin/users/search")
            .then()
                    .statusCode(401);
        }
    }

    private User saveRegisteredUser(final UUID id, final String email, final UserRole role) {
        final User user = User.newRegistered(id, email, "user-" + id);
        user.changeRole(role);
        return this.userRepository.save(user);
    }
}
