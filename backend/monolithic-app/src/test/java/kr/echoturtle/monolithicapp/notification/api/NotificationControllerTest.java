package kr.echoturtle.monolithicapp.notification.api;

import io.restassured.http.ContentType;
import kr.echoturtle.monolithicapp._support.AbstractRestAssuredIntegrationTest;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationContractTestFixtures;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/**
 * 알림 inbox endpoint 계약 회귀를 검증한다.
 */
class NotificationControllerTest extends AbstractRestAssuredIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";

    @Autowired
    private NotificationContractTestFixtures fixtures;

    @Nested
    class List_notifications {

        @Test
        void list_happyPath_returns200() {
            final UUID userId = fixtures.createRegisteredUser();
            fixtures.insertNotifications(userId, 3);
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(200)
                    .body("items", notNullValue())
                    .body("hasMore", is(false));
        }

        @Test
        void list_cursorPagination_nextCursorPresent() {
            final UUID userId = fixtures.createRegisteredUser();
            fixtures.insertNotifications(userId, 5);
            final String token = issueAccessToken(userId);

            final String nextCursor = given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("size", 2)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(200)
                    .body("hasMore", is(true))
                    .body("nextCursor", not(emptyOrNullString()))
                    .extract()
                    .path("nextCursor");

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("size", 2)
                    .queryParam("cursor", nextCursor)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(200);
        }

        @Test
        void list_corruptedCursor_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("cursor", "INVALID-CURSOR-VALUE")
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }

        @Test
        void list_invalidFilter_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("filter", "archived")
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }

        @Test
        void list_sizeZero_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("size", 0)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }

        @Test
        void list_sizeOverMax_returns400() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .queryParam("size", 101)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(400)
                    .body("code", is("NOTIF_002"));
        }
    }

    @Nested
    class Unread_count {

        @Test
        void unreadCount_returnsCount() {
            final UUID userId = fixtures.createRegisteredUser();
            fixtures.insertNotifications(userId, 3);
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications/unread-count")
            .then()
                    .statusCode(200)
                    .body("count", is(3));
        }
    }

    @Nested
    class Mark_read {

        @Test
        void markRead_happy_alreadyReadFalse() {
            final UUID userId = fixtures.createRegisteredUser();
            final UUID notificationId = fixtures.insertNotification(userId, null);
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .accept(ContentType.JSON)
            .when()
                    .post("/api/v1/notifications/{id}/read", notificationId)
            .then()
                    .statusCode(200)
                    .body("notificationId", is(notificationId.toString()))
                    .body("alreadyRead", is(false));
        }

        @Test
        void markRead_twice_alreadyReadTrue() {
            final UUID userId = fixtures.createRegisteredUser();
            final UUID notificationId = fixtures.insertNotification(userId, null);
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
            .when()
                    .post("/api/v1/notifications/{id}/read", notificationId)
            .then()
                    .statusCode(200);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .accept(ContentType.JSON)
            .when()
                    .post("/api/v1/notifications/{id}/read", notificationId)
            .then()
                    .statusCode(200)
                    .body("alreadyRead", is(true));
        }
    }

    @Nested
    class Mark_all_read {

        @Test
        void markAllRead_1500rows_allUpdated() {
            final UUID userId = fixtures.createRegisteredUser();
            fixtures.insertNotifications(userId, 1500);
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .header("Origin", ALLOWED_ORIGIN)
                    .accept(ContentType.JSON)
            .when()
                    .post("/api/v1/notifications/read-all")
            .then()
                    .statusCode(200)
                    .body("updated", is(1500));

            final int remaining = fixtures.countNotifications(userId) - fixtures.countReadNotifications(userId);
            org.assertj.core.api.Assertions.assertThat(remaining).isZero();
        }
    }

    @Nested
    class No_stub_fields {

        @Test
        void response_doesNotContainStubFields() {
            final UUID userId = fixtures.createRegisteredUser();
            final String token = issueAccessToken(userId);

            given()
                    .header("Authorization", "Bearer " + token)
                    .accept(ContentType.JSON)
            .when()
                    .get("/api/v1/notifications")
            .then()
                    .statusCode(200)
                    .body("$", not(hasItems("totalCount", "page")))
                    .body("nextCursor", nullValue())
                    .body("hasMore", is(false));
        }
    }
}
