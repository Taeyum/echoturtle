package kr.echoturtle.engagement.arch;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.freeze.FreezingArchRule;
import kr.echoturtle.common.archunitrules.KafkaConsumerMustVerifyCeSource;
import kr.echoturtle.common.archunitrules.NoSelfConsume;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

/**
 * engagement-service 아키텍처 규칙 검증 테스트.
 *
 * <ul>
 *   <li>Rule 1: 5계층 의존성 방향 강제 (api→app→domain←infra, scheduler→app/infra)</li>
 *   <li>Rule 5: Kafka self-consume 금지</li>
 *   <li>Rule 6: Consumer 는 ce_source 를 반드시 검증한다</li>
 * </ul>
 *
 * <p>engagement-service 는 Controller DTO 가 domain 타입(enum, 엔티티)을 직접 변환하는
 * Adapter 패턴을 채택하므로 api → domain 방향의 참조를 허용한다.</p>
 *
 * <p>scheduler 계층은 application + infrastructure 를 조합하여 스케줄링 처리를 담당하므로
 * application + infrastructure + domain 접근을 허용한다.</p>
 *
 * @since 2026-05-11
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.engagement",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class EngagementArchTest {

    /**
     * 5계층 의존성 방향 강제 규칙.
     *
     * <p>api 계층은 Adapter 역할로 domain 타입을 직접 변환하므로 domain 접근을 허용한다.
     * infrastructure 계층은 application 만 접근 가능하다.
     * scheduler 계층은 application + infrastructure + domain 에 접근 가능하다.</p>
     *
     * <p>{@link FreezingArchRule#freeze} 로 기존 위반은 baseline 으로 동결한다.
     * baseline 파일 ({@code archunit_store/EngagementArchTest_layered.txt}) 는 commit 에 포함되며,
     * 신규 위반만 fail 한다. 기존 위반 해소 후에는 baseline 파일을 정리한다.</p>
     */
    @ArchTest
    static final ArchRule layered = FreezingArchRule.freeze(layeredArchitecture()
            .consideringAllDependencies()
            .layer("api").definedBy("..api..")
            .layer("application").definedBy("..application..")
            .layer("domain").definedBy("..domain..")
            .layer("infrastructure").definedBy("..infrastructure..")
            .layer("scheduler").definedBy("..scheduler..")
            .whereLayer("api").mayNotBeAccessedByAnyLayer()
            .whereLayer("application").mayOnlyBeAccessedByLayers("api", "scheduler")
            .whereLayer("domain").mayOnlyBeAccessedByLayers("api", "application", "infrastructure", "scheduler")
            .whereLayer("infrastructure").mayOnlyBeAccessedByLayers("application", "scheduler")
            .whereLayer("scheduler").mayNotBeAccessedByAnyLayer()
            .allowEmptyShould(true)
            .as("kr.echoturtle.engagement — 5계층 의존성 방향 강제 (api→app→domain←infra, scheduler→app/infra)"));

    /**
     * Kafka self-consume 금지 규칙.
     */
    @ArchTest
    static final ArchRule noSelfConsume = NoSelfConsume.forPackage("kr.echoturtle.engagement")
            .allowEmptyShould(true);

    /**
     * Consumer 의 ce_source 검증 강제 규칙.
     */
    @ArchTest
    static final ArchRule ceSourceVerification =
            KafkaConsumerMustVerifyCeSource.forPackage("kr.echoturtle.engagement")
                    .allowEmptyShould(true);

    /**
     * api.dto 패키지가 application 패키지를 직접 import 금지 규칙.
     *
     * <p>외부 API 응답 DTO (api.dto) 는 domain 타입만 직접 참조하며,
     * application 계층 서비스/유스케이스를 직접 import 하지 않는다.
     * application 패키지 내 Port 인터페이스는 infrastructure adapter 가 구현하며
     * api 계층은 Port 를 직접 참조하지 않는다.</p>
     */
    @ArchTest
    static final ArchRule apiDtoDoesNotImportApplicationLayer = noClasses()
            .that(resideInAPackage("..api.dto.."))
            .should().dependOnClassesThat(resideInAPackage("..application.."))
            .allowEmptyShould(true)
            .as("api.dto 패키지는 application 패키지를 직접 import 하지 않는다");
}
