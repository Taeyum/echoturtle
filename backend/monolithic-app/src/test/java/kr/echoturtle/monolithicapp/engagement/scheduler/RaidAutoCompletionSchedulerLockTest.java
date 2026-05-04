package kr.echoturtle.monolithicapp.engagement.scheduler;

import kr.echoturtle.monolithicapp.engagement.infrastructure.scheduler.RaidAutoCompletionScheduler;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link RaidAutoCompletionScheduler} 분산락 어노테이션 적용 여부를 검증한다.
 *
 * <p>Spring Context 없이 리플렉션으로 어노테이션 메타데이터를 검사하는 단위 테스트.
 * 분산락 속성 값이 의도한 대로 설정되어 있는지 컴파일 타임에 보장한다.</p>
 *
 * @since 2026-05-03
 */
@DisplayName("RaidAutoCompletionScheduler — 분산락 어노테이션 검증")
class RaidAutoCompletionSchedulerLockTest {

    private static final String CRON_METHOD_NAME = "completeExpiredActiveRaids";

    @Nested
    @DisplayName("@SchedulerLock 어노테이션 존재 여부")
    class SchedulerLockPresence {

        @Test
        @DisplayName("completeExpiredActiveRaids 메서드에 @SchedulerLock이 존재한다")
        void schedulerLock_어노테이션이_존재한다() throws NoSuchMethodException {
            // Given
            final Method method = RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME);

            // When & Then
            assertThat(method.isAnnotationPresent(SchedulerLock.class))
                    .as("completeExpiredActiveRaids 에 @SchedulerLock 이 선언되어야 한다")
                    .isTrue();
        }

        @Test
        @DisplayName("completeExpiredActiveRaids 메서드에 @Scheduled도 함께 존재한다")
        void scheduled_어노테이션도_함께_존재한다() throws NoSuchMethodException {
            // Given
            final Method method = RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME);

            // When & Then
            assertThat(method.isAnnotationPresent(Scheduled.class))
                    .as("completeExpiredActiveRaids 에 @Scheduled 가 존재해야 한다")
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("@SchedulerLock 속성 값 검증")
    class SchedulerLockAttributes {

        @Test
        @DisplayName("락 이름이 'engagement.raid-auto-completion'이다")
        void 락_이름이_올바르다() throws NoSuchMethodException {
            // Given
            final Method method = RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME);
            final SchedulerLock lock = method.getAnnotation(SchedulerLock.class);

            // When & Then
            assertThat(lock.name())
                    .as("락 이름이 'engagement.raid-auto-completion' 이어야 한다")
                    .isEqualTo("engagement.raid-auto-completion");
        }

        @Test
        @DisplayName("lockAtMostFor이 'PT50S'이다")
        void lockAtMostFor_값이_올바르다() throws NoSuchMethodException {
            // Given
            final Method method = RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME);
            final SchedulerLock lock = method.getAnnotation(SchedulerLock.class);

            // When & Then
            assertThat(lock.lockAtMostFor())
                    .as("lockAtMostFor 이 'PT50S' 이어야 한다 (cron 60초 주기보다 짧게)")
                    .isEqualTo("PT50S");
        }

        @Test
        @DisplayName("lockAtLeastFor이 'PT5S'이다")
        void lockAtLeastFor_값이_올바르다() throws NoSuchMethodException {
            // Given
            final Method method = RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME);
            final SchedulerLock lock = method.getAnnotation(SchedulerLock.class);

            // When & Then
            assertThat(lock.lockAtLeastFor())
                    .as("lockAtLeastFor 이 'PT5S' 이어야 한다 (too-fast duplicate run 방지)")
                    .isEqualTo("PT5S");
        }
    }

    @Nested
    @DisplayName("@Scheduled 속성 값 검증")
    class ScheduledAttributes {

        @Test
        @DisplayName("cron 표현식이 매 분 0초 실행이다")
        void cron_표현식이_올바르다() throws NoSuchMethodException {
            // Given
            final Method method = RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME);
            final Scheduled scheduled = method.getAnnotation(Scheduled.class);

            // When & Then
            assertThat(scheduled.cron())
                    .as("cron 이 '0 * * * * *' (매 분 0초) 이어야 한다")
                    .isEqualTo("0 * * * * *");
        }

        @Test
        @DisplayName("timezone이 Asia/Seoul이다")
        void timezone이_올바르다() throws NoSuchMethodException {
            // Given
            final Method method = RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME);
            final Scheduled scheduled = method.getAnnotation(Scheduled.class);

            // When & Then
            assertThat(scheduled.zone())
                    .as("zone 이 'Asia/Seoul' 이어야 한다")
                    .isEqualTo("Asia/Seoul");
        }
    }

    @Nested
    @DisplayName("리플렉션 안전성")
    class ReflectionSafety {

        @Test
        @DisplayName("메서드 시그니처가 public void이고 파라미터가 없다")
        void 메서드_시그니처가_올바르다() {
            // When & Then
            assertThatCode(() -> RaidAutoCompletionScheduler.class.getMethod(CRON_METHOD_NAME))
                    .as("public void completeExpiredActiveRaids() 메서드가 존재해야 한다")
                    .doesNotThrowAnyException();
        }
    }
}
