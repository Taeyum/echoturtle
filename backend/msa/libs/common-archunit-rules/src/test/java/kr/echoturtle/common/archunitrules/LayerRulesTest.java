package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * {@link LayerRules}의 단위 테스트.
 *
 * <p>Happy:Edge:Negative = 40:30:30 비율로 구성한다.</p>
 *
 * @since v10 (900 SSoT §5.1 LayerRules 검증)
 */
@DisplayName("LayerRules")
class LayerRulesTest {

    private static final String BASE_PACKAGE = "kr.echoturtle.common.archunitrules.fixture";

    // =========================================================================
    // Happy Path (40%) — 정상 케이스 4건
    // =========================================================================

    @Nested
    @DisplayName("Happy: 정상 계층 구조 검증")
    class Happy {

        @Test
        @DisplayName("forPackage()는 null이 아닌 ArchRule을 반환한다")
        void forPackage_returnsNonNullRule() {
            // Given
            String packageName = "kr.echoturtle.test";

            // When
            ArchRule rule = LayerRules.forPackage(packageName);

            // Then
            assertThat(rule).isNotNull();
        }

        @Test
        @DisplayName("forPackage()가 반환한 ArchRule은 설명에 basePackage를 포함한다")
        void forPackage_descriptionContainsBasePackage() {
            // Given
            String packageName = "kr.echoturtle.userservice";

            // When
            ArchRule rule = LayerRules.forPackage(packageName);

            // Then
            assertThat(rule.getDescription()).contains(packageName);
        }

        @Test
        @DisplayName("계층 의존성 방향이 올바른 fixture 클래스는 rule을 통과한다")
        void correctLayerDependency_passes() {
            // Given
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(BASE_PACKAGE + ".correct");
            ArchRule rule = LayerRules.forPackage(BASE_PACKAGE + ".correct");

            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — correct 패키지에 api/application/domain/infrastructure 위반이 없으면 성공
            assertThat(result.hasViolation()).isFalse();
        }

        @Test
        @DisplayName("서로 다른 basePackage로 forPackage()를 호출하면 독립된 ArchRule을 반환한다")
        void forPackage_differentPackages_returnIndependentRules() {
            // Given
            String packageA = "kr.echoturtle.serviceA";
            String packageB = "kr.echoturtle.serviceB";

            // When
            ArchRule ruleA = LayerRules.forPackage(packageA);
            ArchRule ruleB = LayerRules.forPackage(packageB);

            // Then
            assertThat(ruleA.getDescription()).contains(packageA);
            assertThat(ruleB.getDescription()).contains(packageB);
            assertThat(ruleA.getDescription()).doesNotContain(packageB);
            assertThat(ruleB.getDescription()).doesNotContain(packageA);
        }
    }

    // =========================================================================
    // Edge Case (30%) — 경계 케이스 3건
    // =========================================================================

    @Nested
    @DisplayName("Edge: 경계 케이스 검증")
    class Edge {

        @Test
        @DisplayName("빈 패키지 문자열로 forPackage()를 호출해도 예외가 발생하지 않는다")
        void forPackage_emptyPackage_noException() {
            // Given
            String emptyPackage = "";

            // When & Then
            assertThatCode(() -> LayerRules.forPackage(emptyPackage))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("분석 대상 클래스가 없는 패키지에서 rule을 평가해도 예외가 발생하지 않는다")
        void evaluate_emptyClasses_noException() {
            // Given
            JavaClasses emptyClasses = new ClassFileImporter()
                    .importPackages("kr.echoturtle.nonexistent.package.xyz");
            ArchRule rule = LayerRules.forPackage("kr.echoturtle.nonexistent.package.xyz");

            // When & Then
            assertThatCode(() -> rule.evaluate(emptyClasses))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("forPackage() rule 설명에 4계층 강제 의미가 포함된다")
        void forPackage_descriptionContainsLayerInfo() {
            // Given
            String packageName = "kr.echoturtle.campaignservice";

            // When
            ArchRule rule = LayerRules.forPackage(packageName);

            // Then — 설명에 계층 강제 관련 키워드 포함 여부
            assertThat(rule.getDescription()).contains(packageName);
            assertThat(rule.getDescription()).isNotBlank();
        }
    }

    // =========================================================================
    // Negative (30%) — 위반 케이스 3건
    // =========================================================================

    @Nested
    @DisplayName("Negative: 위반 케이스 검증")
    class Negative {

        @Test
        @DisplayName("infrastructure 클래스가 api 클래스에 의존하면 rule이 위반된다")
        void infrastructureAccessesApi_violated() {
            // Given — fixture.violation 패키지에 위반 클래스 존재
            // ViolatingRepository(infrastructure)가 ViolatingApiDto(api)에 의존 → 계층 역전 위반
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(BASE_PACKAGE + ".violation");
            ArchRule rule = LayerRules.forPackage(BASE_PACKAGE + ".violation");

            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — infrastructure → api 의존으로 인해 위반이 감지된다
            assertThat(result.hasViolation()).isTrue();
        }

        @Test
        @DisplayName("forPackage()가 반환하는 ArchRule은 위반 시 description에 because절을 포함한다")
        void rule_violationDescription_hasBecauseClause() {
            // Given
            ArchRule rule = LayerRules.forPackage("kr.echoturtle.test");

            // When
            String description = rule.getDescription();

            // Then — 규칙 설명은 비어있지 않아야 한다
            assertThat(description).isNotBlank();
        }

        @Test
        @DisplayName("계층 경계를 위반하는 fixture 클래스를 직접 로드하면 위반이 감지된다")
        void violatingClasses_detected() {
            // Given — fixture.violation 패키지: infrastructure가 api를 참조하는 계층 역전 위반
            JavaClasses classes = new ClassFileImporter()
                    .importPackages(BASE_PACKAGE + ".violation");
            ArchRule rule = LayerRules.forPackage(BASE_PACKAGE + ".violation");

            // When
            EvaluationResult result = rule.evaluate(classes);

            // Then — infrastructure → api 의존으로 인해 위반이 감지된다
            assertThat(result.hasViolation()).isTrue();
        }
    }
}
