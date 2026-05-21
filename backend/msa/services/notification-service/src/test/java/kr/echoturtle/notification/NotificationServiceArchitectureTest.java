package kr.echoturtle.notification;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import kr.echoturtle.common.archunitrules.KafkaConsumerMustVerifyCeSource;
import kr.echoturtle.common.archunitrules.LayerRules;
import kr.echoturtle.common.archunitrules.NoSelfConsume;
import org.springframework.stereotype.Repository;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

/**
 * notification-service 레이어 아키텍처 강화 룰.
 *
 * <p>PushSubscription 도메인 도입 이후 domain / infrastructure 계층의 실질적인 의존 방향 위반을 차단한다.
 * api / application / Kafka consumer 계층은 후속 Story 에서 추가될 예정이므로 관련 룰은 아직 allowEmptyShould 를 유지한다.</p>
 *
 * <ul>
 *   <li>Rule 1: 4계층 의존성 방향 강제 — api/application 미도입으로 allowEmptyShould(true)</li>
 *   <li>Rule 2: @Entity 클래스는 domain 패키지에만 존재한다</li>
 *   <li>Rule 3: @Repository 클래스는 infrastructure.persistence 패키지에만 존재한다</li>
 *   <li>Rule 5: Kafka self-consume 금지 — Kafka 미도입으로 allowEmptyShould(true)</li>
 *   <li>Rule 6: Consumer 는 ce_source 를 반드시 검증한다 — Kafka 미도입으로 allowEmptyShould(true)</li>
 * </ul>
 *
 * @since 2026-05-17
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.notification",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class NotificationServiceArchitectureTest {

    /**
     * 4계층 의존성 방향 강제 규칙.
     *
     * <p>api / application 계층이 후속 Story 에서 추가되기 전까지 allowEmptyShould(true) 를 유지한다.</p>
     */
    @ArchTest
    static final ArchRule layered = LayerRules.forPackage("kr.echoturtle.notification")
            .allowEmptyShould(true);

    /**
     * @Entity 클래스는 domain 패키지에만 위치해야 한다는 규칙.
     */
    @ArchTest
    static final ArchRule entityInDomainOnly = classes()
            .that().areAnnotatedWith(Entity.class)
            .should().resideInAPackage("..domain..")
            .as("@Entity 클래스는 ..domain.. 패키지에만 존재해야 한다");

    /**
     * @Repository 클래스는 infrastructure.persistence 패키지에만 위치해야 한다는 규칙.
     */
    @ArchTest
    static final ArchRule repositoryInInfrastructureOnly = classes()
            .that().areAnnotatedWith(Repository.class)
            .should().resideInAPackage("..infrastructure.persistence..")
            .as("@Repository 클래스는 ..infrastructure.persistence.. 패키지에만 존재해야 한다");

    /**
     * Kafka self-consume 금지 규칙.
     *
     * <p>Kafka consumer 가 후속 Story 에서 추가되기 전까지 allowEmptyShould(true) 를 유지한다.</p>
     */
    @ArchTest
    static final ArchRule noSelfConsume =
            NoSelfConsume.forPackage("kr.echoturtle.notification").allowEmptyShould(true);

    /**
     * Consumer 의 ce_source 검증 강제 규칙.
     *
     * <p>Kafka consumer 가 후속 Story 에서 추가되기 전까지 allowEmptyShould(true) 를 유지한다.</p>
     */
    @ArchTest
    static final ArchRule ceSourceVerification =
            KafkaConsumerMustVerifyCeSource.forPackage("kr.echoturtle.notification")
                    .allowEmptyShould(true);
}
