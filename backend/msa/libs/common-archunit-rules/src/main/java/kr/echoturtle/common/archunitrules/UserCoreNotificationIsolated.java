package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * user-core와 notification module 간 경계 침범을 금지하는 ArchUnit rule을 제공한다.
 *
 * <p>v10 900 SSoT §5.1 Rule 2 (NO_CIRCULAR_ARCH_DEPENDENCY, user-notification 특화) 기반 신규 작성.</p>
 *
 * <p>User core와 notification module의 양방향 의존은 순환 참조와 배포 경계 붕괴를 유발한다.
 * notification module 외부는 {@code notification.application.port}와
 * {@code notification.event}만 진입점으로 사용해야 한다.</p>
 *
 * <p>강제하는 경계:</p>
 * <ul>
 *   <li>외부 모듈은 {@code notification.domain}, {@code notification.infrastructure},
 *       {@code notification.application.service} 내부에 직접 의존하지 않는다.</li>
 *   <li>notification 모듈은 user core 구현({@code user.domain},
 *       {@code user.infrastructure})에 직접 의존하지 않는다.</li>
 * </ul>
 *
 * @since v10 (900 SSoT §5.1 Rule 2 C2 UserCoreNotificationIsolated)
 */
public final class UserCoreNotificationIsolated {

    private UserCoreNotificationIsolated() {
    }

    /**
     * 주어진 기본 패키지 하위에서 외부 모듈이 notification 내부에 직접 의존하지 못하는 규칙을 반환한다.
     *
     * <p>외부에서 접근 가능한 진입점: {@code notification.application.port}, {@code notification.event}.</p>
     *
     * @param basePackage 분석 대상 루트 패키지 (예: {@code "kr.echoturtle.userservice"})
     * @return 외부 모듈의 notification 내부 직접 의존을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.1 Rule 2)
     */
    public static ArchRule forPackage(String basePackage) {
        return noClasses()
                .that().resideOutsideOfPackages(
                        basePackage + ".notification..",
                        basePackage + ".notification"
                )
                .and().resideInAPackage(basePackage + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        basePackage + ".notification.domain..",
                        basePackage + ".notification.infrastructure..",
                        basePackage + ".notification.application.service.."
                )
                .because("900 §5.1 Rule 2: 외부 모듈은 notification.application.port와 "
                        + "notification.event만 진입점으로 사용한다. "
                        + "notification 내부(domain/infrastructure/application.service) 직접 의존 금지.")
                .as(basePackage + " — notification 내부 직접 의존 금지 (USER_CORE_NOTIFICATION_ISOLATED)");
    }

    /**
     * notification 모듈이 user core 구현에 직접 의존하지 못하는 규칙을 반환한다.
     *
     * <p>notification 모듈은 user core의 Port/Event를 통해서만 참조해야 한다.</p>
     *
     * @param basePackage 분석 대상 루트 패키지
     * @return notification 모듈의 user core 내부 직접 의존을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.1 Rule 2)
     */
    public static ArchRule notificationDoesNotDependOnUserCore(String basePackage) {
        return noClasses()
                .that().resideInAPackage(basePackage + ".notification..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        basePackage + ".user.domain..",
                        basePackage + ".user.infrastructure.."
                )
                .because("900 §5.1 Rule 2: notification 모듈은 user core 구현에 직접 의존하지 않는다. "
                        + "Port 또는 Event를 경유한다.")
                .as(basePackage + " — notification → user core 내부 직접 의존 금지");
    }
}
