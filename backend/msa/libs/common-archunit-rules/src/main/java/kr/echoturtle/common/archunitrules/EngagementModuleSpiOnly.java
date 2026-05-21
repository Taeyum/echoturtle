package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Engagement module 외부 접근이 SPI surface만 허용되도록 강제하는 ArchUnit rule을 제공한다.
 *
 * <p>v10 900 SSoT §5.1 Rule 4 (NO_REQUIRES_NEW_WITHOUT_BEAN_PROXY, Engagement Modulith SPI 일반화)
 * 기반 신규 작성.</p>
 *
 * <p>Engagement module은 게이미피케이션 경계로, 외부 모듈이 내부 구현에 직접 접근하면
 * 모듈 경계가 무너지고 배포 독립성이 손실된다.
 * 외부 모듈은 {@code engagement.application.port}로 정의된 SPI surface를 통해서만 접근한다.</p>
 *
 * <p>추가로 {@code @Transactional(propagation = REQUIRES_NEW)} 선언은
 * self-invocation AOP 프록시 우회를 방지하기 위해 반드시 별도 Spring Bean에서 사용해야 한다.
 * 같은 클래스 내에서 {@code REQUIRES_NEW} 메서드를 호출하면 AOP가 적용되지 않는다.</p>
 *
 * @since v10 (900 SSoT §5.1 Rule 4 C2 EngagementModuleSpiOnly)
 */
public final class EngagementModuleSpiOnly {

    private EngagementModuleSpiOnly() {
    }

    /**
     * 주어진 기본 패키지 하위에서 외부 모듈이 engagement 내부에 직접 의존하지 못하는 규칙을 반환한다.
     *
     * <p>외부에서 접근 가능한 진입점: {@code engagement.application.port}만 허용.</p>
     *
     * @param basePackage 분석 대상 루트 패키지 (예: {@code "kr.echoturtle.engagementservice"})
     * @return 외부 모듈의 engagement 내부 직접 의존을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.1 Rule 4)
     */
    public static ArchRule forPackage(String basePackage) {
        return noClasses()
                .that().resideOutsideOfPackages(
                        basePackage + ".engagement..",
                        basePackage + ".engagement"
                )
                .and().resideInAPackage(basePackage + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        basePackage + ".engagement.domain..",
                        basePackage + ".engagement.infrastructure..",
                        basePackage + ".engagement.application.service.."
                )
                .because("900 §5.1 Rule 4: 외부 모듈은 engagement.application.port(SPI) 만 접근 가능하다. "
                        + "engagement 내부(domain/infrastructure/application.service) 직접 의존 금지.")
                .as(basePackage + " — engagement SPI surface 외 직접 의존 금지 (ENGAGEMENT_MODULE_SPI_ONLY)");
    }

    /**
     * 주어진 기본 패키지 하위에서 engagement 도메인 외부가 engagement 내부 구현에 직접 접근하지 못하는 규칙을 반환한다.
     *
     * <p>외부 접근 허용 범위: {@code engagement.application.port} 패키지만 진입점으로 허용한다.
     * {@code engagement.domain}, {@code engagement.infrastructure},
     * {@code engagement.application.service}는 내부 구현이므로 외부 직접 접근 금지.</p>
     *
     * @param basePackage     분석 대상 루트 패키지
     * @param engagementModule engagement 모듈 패키지 경로 (예: {@code "engagement"})
     * @return engagement SPI 강제 규칙
     * @since v10 (900 SSoT §5.1 Rule 4)
     */
    public static ArchRule forPackageWithEngagementModule(String basePackage, String engagementModule) {
        String engagementBase = basePackage + "." + engagementModule;
        return noClasses()
                .that().resideOutsideOfPackages(
                        engagementBase + "..",
                        engagementBase
                )
                .and().resideInAPackage(basePackage + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        engagementBase + ".domain..",
                        engagementBase + ".infrastructure..",
                        engagementBase + ".application.service.."
                )
                .because("900 §5.1 Rule 4: " + engagementModule + " 외부 모듈은 SPI(port) 만 접근 가능하다.")
                .as(basePackage + " — " + engagementModule + " SPI surface 외 직접 의존 금지");
    }
}
