package kr.echoturtle.monolithicapp.notification.api;

import io.restassured.http.ContentType;
import kr.echoturtle.monolithicapp._support.AbstractRestAssuredIntegrationTest;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationContractTestFixtures;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

/**
 * 알림 토글 설정 endpoint 와 alias 헤더 계약 회귀를 검증한다.
 */
class UserNotificationPreferenceControllerTest extends AbstractRestAssuredIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";

    @Autowired
    private NotificationContractTestFixtures fixtures;

    @Nested
    class Get_preference {

        @Test
        void getPreference_defaultLazyInsert_returnsDefaults() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/users/me/notification-preferences")
            .then()
                    .statusCode(200)
                    .body("raidStartEnabled", is(true))
                    .body("pointsEarnedEnabled", is(true))
                    .body("raidEndEnabled", is(true))
                    .body("webPushEnabled", is(false))
                    .body("updatedAt", notNullValue());
        }
    }

    @Nested
    class Patch_preference {

        @Test
        void patchPreference_validField_returns200() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .contentType(ContentType.JSON)
                    .body("{\"raidStartEnabled\": false}")
            .when()
                    .patch("/api/v1/users/me/notification-preferences")
            .then()
                    .statusCode(200)
                    .body("raidStartEnabled", is(false));
        }

        @Test
        void patchPreference_unknownKey_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .contentType(ContentType.JSON)
                    .body("{\"unknownKey\": true}")
            .when()
                    .patch("/api/v1/users/me/notification-preferences")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }

        @Test
        void patchPreference_nullValue_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .contentType(ContentType.JSON)
                    .body("{\"raidStartEnabled\": null}")
            .when()
                    .patch("/api/v1/users/me/notification-preferences")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }

        @Test
        void patchPreference_nonBooleanValue_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .contentType(ContentType.JSON)
                    .body("{\"raidStartEnabled\": \"yes\"}")
            .when()
                    .patch("/api/v1/users/me/notification-preferences")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }

        @Test
        void patchPreference_emptyBody_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .contentType(ContentType.JSON)
                    .body("{}")
            .when()
                    .patch("/api/v1/users/me/notification-preferences")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }
    }

    @Nested
    class Alias_headers {

        @Test
        void aliasPatch_deprecationSunsetLinkHeaders_allPresent() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .contentType(ContentType.JSON)
                    .body("{\"raidStartEnabled\": true}")
            .when()
                    .patch("/api/v1/users/me/notifications")
            .then()
                    .statusCode(200)
                    .header("Deprecation", is("true"))
                    .header("Sunset", notNullValue())
                    .header("Link", notNullValue());
        }

        @Test
        void aliasGet_notExposed_returns4xx() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/users/me/notifications")
            .then()
                    .statusCode(org.hamcrest.Matchers.anyOf(
                            org.hamcrest.Matchers.is(404),
                            org.hamcrest.Matchers.is(405)
                    ));
        }
    }
}
