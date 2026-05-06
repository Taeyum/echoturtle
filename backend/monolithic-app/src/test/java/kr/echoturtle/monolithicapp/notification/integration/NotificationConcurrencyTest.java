package kr.echoturtle.monolithicapp.notification.integration;

import io.restassured.http.ContentType;
import kr.echoturtle.monolithicapp._support.AbstractRestAssuredIntegrationTest;
import kr.echoturtle.monolithicapp.notification.integration._support.NotificationContractTestFixtures;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;

/**
 * 알림 동시성 시나리오 회귀를 검증한다.
 */
class NotificationConcurrencyTest extends AbstractRestAssuredIntegrationTest {

    private static final String ALLOWED_ORIGIN = "http://localhost:5173";

    @Autowired
    private NotificationContractTestFixtures fixtures;

    @Nested
    class Concurrent_mark_read {

        @Test
        void markRead_concurrent10Threads_noLostUpdate() throws Exception {
            final UUID userId = fixtures.createRegisteredUser();
            final UUID notificationId = fixtures.insertNotification(userId, null);
            final String token = issueAccessToken(userId);

            final int threadCount = 10;
            final ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            final CountDownLatch ready = new CountDownLatch(threadCount);
            final CountDownLatch start = new CountDownLatch(1);
            final AtomicInteger alreadyReadCount = new AtomicInteger(0);
            final AtomicInteger firstReadCount = new AtomicInteger(0);

            final List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                    } catch (final InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }

                    final boolean alreadyRead = given()
                            .header("Authorization", "Bearer " + token)
                            .header("Origin", ALLOWED_ORIGIN)
                            .accept(ContentType.JSON)
                    .when()
                            .post("/api/v1/notifications/{id}/read", notificationId)
                    .then()
                            .statusCode(200)
                            .extract()
                            .path("alreadyRead");

                    if (alreadyRead) {
                        alreadyReadCount.incrementAndGet();
                    } else {
                        firstReadCount.incrementAndGet();
                    }
                }));
            }

            ready.await();
            start.countDown();

            for (final Future<?> future : futures) {
                future.get();
            }
            executor.shutdown();

            assertThat(firstReadCount.get())
                    .as("실제 읽음 처리는 정확히 1회만 발생해야 한다")
                    .isEqualTo(1);
            assertThat(alreadyReadCount.get())
                    .as("나머지 9회는 alreadyRead=true 응답이어야 한다")
                    .isEqualTo(9);
        }
    }

    @Nested
    class Mark_all_read_chunk {

        @Test
        void markAllRead_1500rows_chunkCommitAllUpdated() {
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

            final int unreadRemaining = fixtures.countNotifications(userId) - fixtures.countReadNotifications(userId);
            assertThat(unreadRemaining)
                    .as("markAllRead 후 읽지 않은 알림이 없어야 한다")
                    .isZero();
        }
    }
}
