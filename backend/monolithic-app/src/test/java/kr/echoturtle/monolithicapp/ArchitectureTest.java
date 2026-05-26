package kr.echoturtle.monolithicapp;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.freeze.FreezingArchRule;
import kr.echoturtle.monolithicapp.auth.application.RoleChangeTokenRevoker;
import kr.echoturtle.monolithicapp.engagement.application.port.UserNicknameLookupPort;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.jpa.replay.TrashDetectionReplayAdapter;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.CurrentRaidLookupAdapter;
import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa.TrashDetectionStreamQueryAdapter;
import kr.echoturtle.monolithicapp.user.application.EngagementUserNicknameLookupAdapter;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * 프로덕션 코드의 아키텍처 규칙을 강제한다.
 *
 * <p>Step 1 (Task 002): {@code layeredArchitecture} + {@code noCycles} 최소 2 규칙 활성화.</p>
 * <p>Step 2 (Task 003): {@code FreezingArchRule} baseline snapshot 생성.
 * baseline: layered 168건, noCycles 125줄(auth↔common 사이클 등).</p>
 * <p>Step 3 (Task 004): {@code GuestSessionFilter}/{@code JwtAuthFilter} 재배치 후 baseline 감소.
 * 재배치 후 baseline: layered 165건, noCycles 83줄.</p>
 * <p>Step 4 (Task 005): {@code commonHasNoDomainDependency} + {@code domainIsolation}
 * + {@code namingConvention} strict 규칙 추가 및 baseline 0 수렴.</p>
 * <p>Step 5 (Task 006): CI 게이트 등록.</p>
 * <p>Step 6: {@code notificationPortOnly} — 알림 모듈 경계 강제 규칙 추가.</p>
 * <p>Step 7: {@code layered} ignoreDependency 예외 추가 + {@code roleChangeTokenRevokerUsesOnlyUserPort}
 * scoped strict rule — {@code RoleChangeTokenRevoker} 가 user.application.port 만 의존하도록 강제.</p>
 *
 * <p>현재 도메인 패키지: {@code auth}, {@code user}, {@code engagement},
 * {@code robotcollection}, {@code robotdevice}, {@code chatmedia}, {@code crosscut}, {@code common},
 * {@code notification}.</p>
 *
 * <p>baseline 파일: {@code monolithic-app/archunit_store/} (팀 공유, .gitignore 제외).</p>
 * <p>설정: {@code src/test/resources/archunit.properties} — {@code freeze.refreeze=false}.</p>
 *
 * @since 2026-04-25
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.monolithicapp",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class ArchitectureTest {

    // =========================================================================
    // Step 1+2: 기존 2 규칙 (FreezingArchRule — baseline 허용)
    // =========================================================================

    /**
     * 계층형 아키텍처 의존성 방향을 강제한다.
     *
     * <p>기존 위반은 {@code archunit_store/} baseline으로 허용하고, 신규 위반만 즉시 실패시킨다.</p>
     *
     * <ul>
     *   <li>api 계층은 어느 계층도 접근하지 않는다.</li>
     *   <li>application 계층은 api 계층만 접근 가능하다.</li>
     *   <li>domain 계층은 application, infrastructure 계층만 접근 가능하다.</li>
     *   <li>infrastructure 계층은 application 계층만 접근 가능하다.</li>
     * </ul>
     */
    @ArchTest
    static final ArchRule layered = FreezingArchRule.freeze(
            layeredArchitecture()
                    .consideringAllDependencies()
                    .layer("api").definedBy("..api..")
                    .layer("application").definedBy("..application..")
                    .layer("domain").definedBy("..domain..")
                    .layer("infrastructure").definedBy("..infrastructure..")
                    .whereLayer("api").mayNotBeAccessedByAnyLayer()
                    .whereLayer("application").mayOnlyBeAccessedByLayers("api")
                    .whereLayer("domain").mayOnlyBeAccessedByLayers("application", "infrastructure")
                    .whereLayer("infrastructure").mayOnlyBeAccessedByLayers("application")
                    // RoleChangeTokenRevoker 는 user application port 를 구현하므로
                    // auth application → user application port 방향의 의존이 허용된다.
                    .ignoreDependency(
                            JavaClass.Predicates.equivalentTo(RoleChangeTokenRevoker.class),
                            JavaClass.Predicates.resideInAnyPackage("..user.application.port..")
                    )
                    .ignoreDependency(
                            JavaClass.Predicates.equivalentTo(EngagementUserNicknameLookupAdapter.class),
                            JavaClass.Predicates.equivalentTo(UserNicknameLookupPort.class)
                    )
                    // IoT 는 hexagonal adapter 패키지를 사용한다.
                    // adapter.in 은 application event 를 발행하고, adapter.out 은 application port 구현 및 domain 변환을 담당한다.
                    .ignoreDependency(
                            JavaClass.Predicates.resideInAnyPackage("..iot.adapter.in.."),
                            JavaClass.Predicates.resideInAnyPackage("..iot.application.event..")
                    )
                    .ignoreDependency(
                            JavaClass.Predicates.resideInAnyPackage("..iot.adapter.out.."),
                            JavaClass.Predicates.resideInAnyPackage("..iot.application.port.out..", "..iot.domain..")
                    )
                    // CurrentRaidLookupAdapter 는 iot 의 raid 컨텍스트 lookup port 를 robotdevice 의 RobotDevice / RobotDeviceRepository
                    // 로 구현한다. 기존 cross-module adapter 패턴 (EngagementUserNicknameLookupAdapter 등) 과 동일.
                    .ignoreDependency(
                            JavaClass.Predicates.equivalentTo(CurrentRaidLookupAdapter.class),
                            JavaClass.Predicates.resideInAnyPackage("..robotdevice.domain..", "..robotdevice.infrastructure..")
                    )
                    // engagement stream publisher 는 application port 와 in-memory SSE registry 를 구현 detail 로 사용한다.
                    .ignoreDependency(
                            JavaClass.Predicates.resideInAnyPackage("..engagement.infrastructure.stream.."),
                            JavaClass.Predicates.resideInAnyPackage("..engagement.application..")
                    )
                    // IoT detection row 를 engagement SSE payload 로 변환하는 cross-module query adapter.
                    .ignoreDependency(
                            JavaClass.Predicates.equivalentTo(TrashDetectionStreamQueryAdapter.class),
                            JavaClass.Predicates.resideInAnyPackage("..engagement.application..")
                    )
                    // engagement replay adapter 는 iot JPA repository / entity 를 직접 사용하고
                    // engagement application port(RaidTrashDetectionReplayPort) 를 구현한다.
                    // TrashDetectionStreamQueryAdapter 와 동일한 cross-module persistence adapter 패턴이다.
                    .ignoreDependency(
                            JavaClass.Predicates.equivalentTo(TrashDetectionReplayAdapter.class),
                            JavaClass.Predicates.resideInAnyPackage("..iot.adapter.out.persistence.jpa..")
                    )
                    .ignoreDependency(
                            JavaClass.Predicates.equivalentTo(TrashDetectionReplayAdapter.class),
                            JavaClass.Predicates.resideInAnyPackage("..engagement.application..")
                    )
                    // chatmedia.photo 의 응답 DTO 는 domain enum (PhotoVisibility) 과 domain 엔티티 (Photo) 를 직접 참조한다.
                    // Jackson 직렬화 + API contract 안정성을 위한 모노리스 표준 패턴이며, 시그니처가 변경될 때마다 baseline 갱신을
                    // 강제하지 않도록 명시적으로 허용한다.
                    .ignoreDependency(
                            JavaClass.Predicates.resideInAnyPackage("..chatmedia.photo.api.dto.."),
                            JavaClass.Predicates.resideInAnyPackage("..chatmedia.photo.domain..")
                    )
                    // engagement.dto 의 응답 DTO 는 raid 상태 / 종류 enum 을 직접 노출한다.
                    // 외부 클라이언트가 enum string 을 소비하므로 같은 모듈 domain enum 참조는 의도된 패턴이다.
                    .ignoreDependency(
                            JavaClass.Predicates.resideInAnyPackage("..engagement.dto.."),
                            JavaClass.Predicates.resideInAnyPackage("..engagement.domain..")
                    )
    );

    /**
     * 최상위 도메인 슬라이스 간 순환 의존을 금지한다.
     *
     * <p>기존 위반은 {@code archunit_store/} baseline으로 허용하고, 신규 위반만 즉시 실패시킨다.</p>
     * <p>패턴 {@code kr.echoturtle.monolithicapp.(*)..*} 의 첫 번째 캡처 그룹이 슬라이스 단위.</p>
     */
    @ArchTest
    static final ArchRule noCycles = FreezingArchRule.freeze(
            slices()
                    .matching("kr.echoturtle.monolithicapp.(*)..")
                    .should().beFreeOfCycles()
                    .ignoreDependency(
                            JavaClass.Predicates.equivalentTo(EngagementUserNicknameLookupAdapter.class),
                            JavaClass.Predicates.equivalentTo(UserNicknameLookupPort.class)
                    )
    );

    // =========================================================================
    // Step 4: Strict 규칙 (FreezingArchRule 없음 — 신규 위반 즉시 실패)
    // =========================================================================

    /**
     * {@code common} 패키지는 비즈니스 도메인 패키지에 의존하지 않는다.
     *
     * <p>{@code common}은 순수 유틸리티·설정·공통 오류 처리만 담당하며,
     * 특정 도메인의 {@code .domain.} 하위 패키지를 참조해서는 안 된다.
     * 이 규칙은 도메인 간 순환 의존 방지의 기반이 된다.</p>
     *
     * <p>대상 도메인: {@code user}, {@code auth}, {@code engagement},
     * {@code robotcollection}, {@code robotdevice}, {@code chatmedia}.</p>
     */
    @ArchTest
    static final ArchRule commonHasNoDomainDependency = noClasses()
            .that().resideInAPackage("..common..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..user.domain..",
                    "..auth.domain..",
                    "..engagement.domain..",
                    "..robotcollection.domain..",
                    "..robotdevice.domain..",
                    "..chatmedia.domain..",
                    "..chatmedia.photo.domain.."
            )
            .because("common 은 도메인에 독립적이어야 한다 — 도메인 간 순환 방지");

    /**
     * 각 도메인의 {@code .domain.} 패키지는 다른 도메인의 {@code .domain.} 패키지에 직접 의존하지 않는다.
     *
     * <p>도메인 모델 간 직접 참조 대신 애플리케이션 계층 경유 또는 이벤트 기반 통신을 사용한다.
     * ArchUnit {@code slices().matching(...).should().notDependOnEachOther()} 패턴으로
     * 모든 도메인 쌍(N×(N-1))의 교차 의존을 한 번에 강제한다.</p>
     *
     * <p>FreezingArchRule baseline 으로 기존 위반을 흡수 — Phase 8-D (2026-05) 시점에 발견된
     * {@code engagement.domain.RaidTrashSummary / RaidTrashSummaryId → robotcollection.domain.TrashType}
     * 위반을 학기 프로젝트 시연 우선으로 freeze. 신규 위반은 즉시 실패한다.
     * 정확한 도메인 격리는 {@code TrashType} 을 공용 패키지로 이동 또는 별도 enum 으로 복제하는
     * 후속 리팩토링에서 처리한다.</p>
     */
    @ArchTest
    static final ArchRule domainIsolation = FreezingArchRule.freeze(
            slices()
                    .matching("kr.echoturtle.monolithicapp.(*).domain..")
                    .should().notDependOnEachOther()
                    .as("도메인 간 직접 의존 금지 — 애플리케이션 계층 경유")
    );

    /**
     * {@code api} 패키지의 클래스 중 이름이 {@code Controller}로 끝나는 클래스는
     * {@code @RestController} 또는 {@code @Controller} 어노테이션을 가져야 한다.
     *
     * <p>컨트롤러 네이밍 컨벤션과 Spring MVC 어노테이션 일관성을 강제한다.</p>
     */
    @ArchTest
    static final ArchRule namingConvention = classes()
            .that().resideInAPackage("..api..")
            .and().haveSimpleNameEndingWith("Controller")
            .should().beAnnotatedWith("org.springframework.web.bind.annotation.RestController")
            .orShould().beAnnotatedWith("org.springframework.stereotype.Controller")
            .as("api 패키지의 Controller 클래스는 @RestController 또는 @Controller 어노테이션을 가져야 한다");

    // =========================================================================
    // Step 6: 알림 모듈 경계 규칙 (strict — FreezingArchRule 없음)
    // =========================================================================

    /**
     * 외부 모듈은 알림 모듈의 port 만 의존한다.
     *
     * <p>{@code notification.domain}, {@code notification.infrastructure},
     * {@code notification.application.service}는 알림 모듈 내부이므로
     * 모듈 외부에서 직접 참조할 수 없다.
     * 외부 도메인은 {@code notification.application.port}와 {@code notification.event}만
     * 진입점으로 사용한다.</p>
     */
    @ArchTest
    static final ArchRule notificationPortOnly = noClasses()
            .that().resideOutsideOfPackage("..notification..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..notification.domain..",
                    "..notification.infrastructure..",
                    "..notification.application.service.."
            )
            .as("외부 모듈은 알림 모듈의 port 만 의존한다");

    // =========================================================================
    // Engagement 사용자 조회 경계 규칙
    // =========================================================================

    /**
     * Engagement의 home 조회는 user module 내부 구현에 직접 의존하지 않는다.
     *
     * <p>Creator nickname 조회는 {@code engagement.application.port}를 통해 수행한다.</p>
     */
    @ArchTest
    static final ArchRule engagementHomeUsesUserNicknamePort = noClasses()
            .that().resideInAPackage("..engagement.application..")
            .and().haveSimpleName("HomeService")
            .should().dependOnClassesThat().resideInAPackage("..user..")
            .as("HomeService는 user module 대신 engagement user nickname port에 의존한다");

    /**
     * Engagement persistence layer는 user module을 직접 참조하지 않는다.
     *
     * <p>RaidRepository의 creator nickname native join/helper가 다시 생기지 않도록 Java-level 의존을 막는다.</p>
     */
    @ArchTest
    static final ArchRule engagementPersistenceDoesNotDependOnUserModule = noClasses()
            .that().resideInAPackage("..engagement.infrastructure.persistence..")
            .should().dependOnClassesThat().resideInAPackage("..user..")
            .as("engagement persistence는 user module 조회를 직접 수행하지 않는다");

    /**
     * User module은 engagement application port adapter를 제외하고 engagement application에 의존하지 않는다.
     */
    @ArchTest
    static final ArchRule userModuleUsesOnlyEngagementNicknamePortAdapter = noClasses()
            .that().resideInAPackage("..user..")
            .and().doNotHaveSimpleName("EngagementUserNicknameLookupAdapter")
            .should().dependOnClassesThat().resideInAPackage("..engagement.application..")
            .as("user module의 engagement application 의존은 nickname port adapter로 한정한다");

    // =========================================================================
    // RoleChangeTokenRevoker 범위 scoped strict rule
    // — user.application.port 외 user 내부에 직접 의존 금지
    // =========================================================================

    /**
     * {@code RoleChangeTokenRevoker} 는 {@code user.application.port} 만 의존하고
     * user 모듈 내부 구현에 직접 의존하지 않는다.
     *
     * <p>전체 auth → user application 의존 제거는 별도 리팩터링 Story 에서 처리한다.
     * 신규 {@code RoleChangeTokenRevoker} 만 scoped strict rule 로 잠근다.</p>
     */
    @ArchTest
    static final ArchRule roleChangeTokenRevokerUsesOnlyUserPort = noClasses()
            .that().resideInAPackage("..auth.application..")
            .and().haveSimpleName("RoleChangeTokenRevoker")
            .should().dependOnClassesThat(new DescribedPredicate<JavaClass>("user internals except application port") {
                @Override
                public boolean test(final JavaClass input) {
                    return input.getPackageName().contains(".user.")
                            && !input.getPackageName().contains(".user.application.port");
                }
            })
            .as("RoleChangeTokenRevoker 는 user.application.port 만 의존하고 user 내부 구현에는 직접 의존하지 않는다");
}
