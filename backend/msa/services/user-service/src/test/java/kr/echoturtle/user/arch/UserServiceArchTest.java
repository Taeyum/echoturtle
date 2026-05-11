package kr.echoturtle.user.arch;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import kr.echoturtle.common.archunitrules.KafkaConsumerMustVerifyCeSource;
import kr.echoturtle.common.archunitrules.NoSelfConsume;
import kr.echoturtle.common.archunitrules.UserCoreNotificationIsolated;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * user-service 아키텍처 규칙 검증 테스트.
 *
 * <p>검증하는 규칙:
 * <ol>
 *   <li>Rule 1a: domain 계층이 api 계층을 의존하지 않는다</li>
 *   <li>Rule 1b: infrastructure 계층이 api 계층을 의존하지 않는다</li>
 *   <li>Rule 1c: domain 계층이 application 계층을 의존하지 않는다 (단방향)</li>
 *   <li>Rule 2 (USER_CORE_NOTIFICATION_ISOLATED): user.domain ↔ notification.domain 직접 의존 금지</li>
 *   <li>Rule 5 (NO_SELF_CONSUME): Kafka self-consume 금지 — notification consumer 한정</li>
 *   <li>Rule 6 (KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE): ce_source 헤더 검증 강제</li>
 * </ol>
 * </p>
 *
 * <p>주의: LayerRules.forPackage()는 api → domain 접근을 금지하나,
 * DTO의 from(Entity) 팩토리 메서드 패턴은 Spring MVC 표준이므로
 * 해당 규칙 대신 핵심 의존성 방향만 선택적으로 강제한다.</p>
 *
 * @since 2026-05-10
 */
@AnalyzeClasses(
    packages = {"kr.echoturtle.user", "kr.echoturtle.notification"},
    importOptions = ImportOption.DoNotIncludeTests.class
)
class UserServiceArchTest {

    private static final String USER_BASE = "kr.echoturtle.user";
    private static final String NOTIFICATION_BASE = "kr.echoturtle.notification";

    /**
     * Rule 1a: domain 계층은 api 계층을 의존하지 않는다.
     */
    @ArchTest
    static final ArchRule domain_does_not_depend_on_api =
        noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("..api..")
            .as("domain 계층은 api 계층을 의존하지 않는다");

    /**
     * Rule 1b: infrastructure 계층은 api 계층을 의존하지 않는다.
     */
    @ArchTest
    static final ArchRule infrastructure_does_not_depend_on_api =
        noClasses()
            .that().resideInAPackage("..infrastructure..")
            .should().dependOnClassesThat().resideInAPackage("..api..")
            .as("infrastructure 계층은 api 계층을 의존하지 않는다");

    /**
     * Rule 1c: domain 계층은 application 계층을 의존하지 않는다.
     */
    @ArchTest
    static final ArchRule domain_does_not_depend_on_application =
        noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("..application..")
            .as("domain 계층은 application 계층을 의존하지 않는다");

    /**
     * Rule 2: 외부 모듈은 notification 내부에 직접 의존하지 않는다.
     *
     * <p>접근 가능한 진입점: {@code notification.application.port}, {@code notification.event}.</p>
     */
    @ArchTest
    static final ArchRule user_does_not_access_notification_internals =
        UserCoreNotificationIsolated.forPackage("kr.echoturtle");

    /**
     * Rule 2: notification 모듈은 user core 내부에 직접 의존하지 않는다.
     */
    @ArchTest
    static final ArchRule notification_does_not_depend_on_user_core =
        UserCoreNotificationIsolated.notificationDoesNotDependOnUserCore("kr.echoturtle");

    /**
     * Rule 5: notification consumer의 Kafka self-consume 금지.
     *
     * <p>user-service의 KafkaListener는 notification 패키지에만 있으므로
     * notification 패키지 기준으로 규칙을 적용한다.</p>
     */
    @ArchTest
    static final ArchRule no_self_consume =
        NoSelfConsume.forPackage(NOTIFICATION_BASE).allowEmptyShould(true);

    /**
     * Rule 6: notification consumer의 ce_source 헤더 검증 강제.
     */
    @ArchTest
    static final ArchRule kafka_consumer_must_verify_ce_source =
        KafkaConsumerMustVerifyCeSource.forPackage(NOTIFICATION_BASE);
}
