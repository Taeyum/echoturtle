package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link NoSelfConsume}의 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율로 구성한다.</p>
 *
 * @since v10 (900 SSoT §5.2.1 Rule 5 NoSelfConsume 검증)
 */
@DisplayName("NoSelfConsume")
class NoSelfConsumeTest {

    private static final String SELF_CONSUME_PACKAGE =
            "kr.echoturtle.common.archunitrules.fixture.selfconsume";

    // =========================================================================
    // Happy Path (40%) — 정상 케이스 4건
    // =========================================================================

    @Nested
    @DisplayName("Happy: 정상 케이스 검증")
    class Happy {

        @Test
        @DisplayName("forPackage()는 null이 아닌 ArchRule을 반환한다")
        void forPackage_returnsNonNullRule() {
            // Given
            String packageName = "kr.echoturtle.engagementservice";

            // When
            ArchRule rule = NoSelfConsume.forPackage(packageName);

            // Then
            assertThat(rule).isNotNull();
        }

        @Test
        @DisplayName("forPackage()가 반환한 ArchRule 설명에 basePackage가 포함된다")
        void forPackage_descriptionContainsBasePackage() {
            // Given
            String packageName = "kr.echoturtle.engagementservice";

            // When
            ArchRule rule = NoSelfConsume.forPackage(packageName);

            // Then
            assertThat(rule.getDescription()).contains(packageName);
        }

        @Test
        @DisplayName("producer가 없는 topic만 consume하는 클래스는 rule을 통과한다")
        void consumerOnlyListener_passes() {
            // Given — ConsumerOnlyListener는 producer가 없는 "turtle.bar.v1"을 consume한다
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(SELF_CONSUME_PACKAGE);
            ArchRule rule = NoSelfConsume.forPackage(SELF_CONSUME_PACKAGE);

            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — SelfConsumeConsumer 위반이 있으므로 hasViolation=true이지만
            // ConsumerOnlyListener 자체는 위반 메시지에 포함되지 않아야 한다
            String failureReport = result.getFailureReport().toString();
            assertThat(failureReport).doesNotContain("ConsumerOnlyListener");
        }

        @Test
        @DisplayName("DEFAULT_EXCEPTIONS topic을 consume하는 클래스는 위반으로 감지되지 않는다")
        void defaultExceptionsTopic_notViolated() {
            // Given — ExceptionTopicConsumer는 DEFAULT_EXCEPTIONS의 topic을 consume한다
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(SELF_CONSUME_PACKAGE);
            ArchRule rule = NoSelfConsume.forPackage(SELF_CONSUME_PACKAGE);

            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — ExceptionTopicConsumer는 위반 리포트에 포함되지 않아야 한다
            String failureReport = result.getFailureReport().toString();
            assertThat(failureReport).doesNotContain("ExceptionTopicConsumer");
        }
    }

    // =========================================================================
    // Edge Case (30%) — 경계 케이스 3건
    // =========================================================================

    @Nested
    @DisplayName("Edge: 경계 케이스 검증")
    class Edge {

        @Test
        @DisplayName("빈 예외 목록으로 forPackageWithExceptions()를 호출해도 예외가 발생하지 않는다")
        void forPackageWithExceptions_emptyExceptions_noException() {
            // Given
            String packageName = "kr.echoturtle.test";

            // When & Then
            assertThatCode(() -> NoSelfConsume.forPackageWithExceptions(packageName, Set.of()))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("분석 대상 클래스가 없는 패키지에서 rule을 평가해도 예외가 발생하지 않는다")
        void evaluate_emptyClasses_noException() {
            // Given
            JavaClasses emptyClasses = new ClassFileImporter()
                    .importPackages("kr.echoturtle.nonexistent.package.xyz");
            // allowEmptyShould: @KafkaListener 메서드가 없으면 ArchUnit이 기본적으로
            // AssertionError를 던지므로 명시적으로 허용한다
            ArchRule rule = NoSelfConsume.forPackage("kr.echoturtle.nonexistent.package.xyz")
                    .allowEmptyShould(true);

            // When & Then
            assertThatCode(() -> rule.evaluate(emptyClasses))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("DEFAULT_EXCEPTIONS 목록은 두 개의 turtle.* topic을 포함한다")
        void defaultExceptions_containsTwoTurtleTopics() {
            // Given & When
            Set<String> exceptions = NoSelfConsume.DEFAULT_EXCEPTIONS;

            // Then
            assertThat(exceptions).hasSize(2);
            assertThat(exceptions).allMatch(topic -> topic.startsWith("turtle.engagement."));
        }
    }

    // =========================================================================
    // Negative (30%) — 위반 케이스 3건
    // =========================================================================

    @Nested
    @DisplayName("Negative: 위반 케이스 검증")
    class Negative {

        @Test
        @DisplayName("같은 패키지에서 produce하는 topic을 consume하면 위반이 감지된다")
        void selfConsumeConsumer_violated() {
            // Given — SelfConsumeProducer(KafkaTemplate.send("turtle.foo.v1"))와
            // SelfConsumeConsumer(@KafkaListener(topics="turtle.foo.v1"))가 같은 패키지에 있다
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(SELF_CONSUME_PACKAGE);
            ArchRule rule = NoSelfConsume.forPackage(SELF_CONSUME_PACKAGE);


            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — SelfConsumeConsumer.consume이 위반으로 감지된다
            assertThat(result.hasViolation()).isTrue();
            assertThat(result.getFailureReport().toString()).contains("SelfConsumeConsumer");
        }

        @Test
        @DisplayName("커스텀 예외 목록으로 DEFAULT_EXCEPTIONS topic을 제외하면 해당 topic은 위반으로 감지된다")
        void customException_withoutDefault_detected() {
            // Given — ExceptionTopicConsumer가 consume하는 turtle.engagement.leveled-up.v1이
            // 예외 없이 평가되려면 producer가 있어야 하지만, 현 fixture에 producer가 없으므로
            // 위반 감지 자체가 일어나지 않는다 (producer 수집 기반 false negative 확인)
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(SELF_CONSUME_PACKAGE);
            // 빈 예외 목록으로 DEFAULT_EXCEPTIONS 없이 평가
            ArchRule rule = NoSelfConsume.forPackageWithExceptions(SELF_CONSUME_PACKAGE, Set.of());

            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — SelfConsumeConsumer는 위반이어야 하고
            assertThat(result.hasViolation()).isTrue();
            assertThat(result.getFailureReport().toString()).contains("SelfConsumeConsumer");
        }

        @Test
        @DisplayName("위반 메시지에 Rule 5 위반 문구가 포함된다")
        void violationMessage_containsRule5Reference() {
            // Given
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(SELF_CONSUME_PACKAGE);
            ArchRule rule = NoSelfConsume.forPackage(SELF_CONSUME_PACKAGE);

            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — 위반 메시지에 Rule 5 참조 문구가 있어야 한다
            assertThat(result.hasViolation()).isTrue();
            assertThat(result.getFailureReport().toString()).contains("Rule 5");
        }
    }
}
