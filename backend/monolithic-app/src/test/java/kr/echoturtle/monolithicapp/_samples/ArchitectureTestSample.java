package kr.echoturtle.monolithicapp._samples;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * ArchUnit 샘플 — 도메인×레이어 의존 규칙을 강제한다.
 *
 * <p>설계 근거: docs/01_architecture.md §3.2</p>
 *
 * <ul>
 *   <li>레이어: api → application → domain / infrastructure (단방향).</li>
 *   <li>도메인: 다른 도메인의 api/infrastructure 직접 참조 금지.</li>
 *   <li>도메인 간 통신은 Service Bean 직접 주입 또는 ApplicationEventPublisher.</li>
 * </ul>
 *
 * <p>실제 클래스가 채워지면 본 샘플의 _samples 패키지를 제거하고 _arch 패키지로 옮긴다.</p>
 *
 * @since 2026-04-22
 */
@AnalyzeClasses(packages = "kr.echoturtle.monolithicapp")
public class ArchitectureTestSample {

    /**
     * 레이어 의존 규칙: api → application → domain / infrastructure 단방향.
     */
    @ArchTest
    static final ArchRule layeredArchitecture = layeredArchitecture()
            .consideringAllDependencies()
            .layer("Api").definedBy("..api..")
            .layer("Application").definedBy("..application..")
            .layer("Domain").definedBy("..domain..")
            .layer("Infrastructure").definedBy("..infrastructure..")
            .whereLayer("Api").mayNotBeAccessedByAnyLayer()
            .whereLayer("Application").mayOnlyBeAccessedByLayers("Api", "Application")
            .whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Infrastructure", "Domain")
            .whereLayer("Infrastructure").mayOnlyBeAccessedByLayers("Application", "Infrastructure");

    /**
     * 다른 도메인의 api 패키지를 호출 금지.
     * (도메인 간 통신은 Service Bean 또는 이벤트로만)
     */
    @ArchTest
    static final ArchRule apiCannotBeCalledByOtherDomains = noClasses()
            .that().resideInAnyPackage(
                    "..auth.application..", "..user.application..", "..engagement.application..",
                    "..chatmedia.application..", "..robotdevice.application..", "..robotcollection.application.."
            )
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..auth.api..", "..user.api..", "..engagement.api..",
                    "..chatmedia.api..", "..robotdevice.api..", "..robotcollection.api.."
            );

    /**
     * Infrastructure 는 self-domain 한정.
     * 예: engagement.application 이 user.infrastructure 의 클래스를 참조하는 것 금지.
     * (대신 user.application.UserService bean을 주입)
     */
    @ArchTest
    static final ArchRule infrastructureIsDomainLocal = classes()
            .that().resideInAPackage("..auth.infrastructure..")
            .should().onlyBeAccessed().byClassesThat().resideInAnyPackage("..auth..", "..common..");

    /**
     * Common 패키지는 어디서나 참조 가능하나 어떤 도메인 패키지도 import 하면 안 된다.
     */
    @ArchTest
    static final ArchRule commonHasNoDomainDependency = noClasses()
            .that().resideInAPackage("..common..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..auth..", "..user..", "..engagement..",
                    "..chatmedia..", "..robotdevice..", "..robotcollection.."
            );
}
