package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Turtle 도메인 객체의 포인트 누적 정확성을 검증하는 단위 테스트.
 *
 * <p>DB 락 없이 Turtle 도메인 객체 자체의 포인트 누적 로직이 단일 스레드 환경에서
 * 올바르게 동작하는지 확인한다.</p>
 *
 * <p>Known Limitations: 실제 DB 동시성 격리(Pessimistic Lock)는
 * {@code @SpringBootTest} + ExecutorService 통합 테스트에서 검증해야 한다.</p>
 */
@DisplayName("Turtle 도메인 포인트 누적 정확성")
class TurtleDomainTest {

    @Nested
    @DisplayName("단일 인스턴스 포인트 누적 정확성")
    class AddPointsAccuracy {

        @Test
        @DisplayName("포인트 N번 누적 후 totalPoints가 정확히 합산된다")
        void addPoints_accumulatesCorrectly() {
            final UUID userId = UUID.randomUUID();
            final Turtle turtle = Turtle.builder().userId(userId).build();

            turtle.addPoints(10);
            turtle.addPoints(20);
            turtle.addPoints(5);

            assertThat(turtle.getTotalPoints()).isEqualTo(35);
        }

        @Test
        @DisplayName("0 이하 포인트는 무시된다")
        void addPoints_ignoresNonPositive() {
            final UUID userId = UUID.randomUUID();
            final Turtle turtle = Turtle.builder().userId(userId).build();

            turtle.addPoints(0);
            turtle.addPoints(-5);

            assertThat(turtle.getTotalPoints()).isZero();
            assertThat(turtle.getLevel()).isEqualTo(1);
        }

        @Test
        @DisplayName("레벨업 임계값 도달 시 레벨이 증가하고 초과 exp는 이월된다")
        void addPoints_levelsUpAndCarriesOverExp() {
            final UUID userId = UUID.randomUUID();
            final Turtle turtle = Turtle.builder().userId(userId).build();

            // level=1, threshold=100. 110 point -> level 2, exp=10
            turtle.addPoints(110);

            assertThat(turtle.getLevel()).isEqualTo(2);
            assertThat(turtle.getExp()).isEqualTo(10);
            assertThat(turtle.getTotalPoints()).isEqualTo(110);
        }

        @Test
        @DisplayName("연속 레벨업 시 누적 레벨이 올바르게 계산된다")
        void addPoints_multiLevelUp() {
            final UUID userId = UUID.randomUUID();
            final Turtle turtle = Turtle.builder().userId(userId).build();

            // level=1 임계값 100, level=2 임계값 200, level=3 임계값 300 — 합계 600
            // 600 exp 추가: 600>=100 → exp=500, lv=2 / 500>=200 → exp=300, lv=3 / 300>=300 → exp=0, lv=4
            turtle.addPoints(600);

            assertThat(turtle.getLevel()).isEqualTo(4);
            assertThat(turtle.getExp()).isEqualTo(0);
        }

        @Test
        @DisplayName("누적 적립 결과가 단순 합산과 동일하다")
        void addPoints_sequentialSumMatchesExpected() {
            final UUID userId = UUID.randomUUID();
            final Turtle turtle = Turtle.builder().userId(userId).build();
            final int callCount = 10;
            final int pointsPerCall = 10;

            for (int i = 0; i < callCount; i++) {
                turtle.addPoints(pointsPerCall);
            }

            assertThat(turtle.getTotalPoints()).isEqualTo(callCount * pointsPerCall);
        }
    }
}
