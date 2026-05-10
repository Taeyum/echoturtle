package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

/**
 * MSA 서비스의 계층형 아키텍처 의존성 방향에 대한 baseline guardrail을 제공하는 ArchUnit rule이다.
 *
 * <p>v10 900 SSoT §5.1 Rule 1 (layeredArchitecture) 기반 신규 작성.</p>
 *
 * <p>강제하는 계층 의존성 방향:</p>
 * <ul>
 *   <li>{@code api} 계층은 어느 계층도 접근하지 않는다.</li>
 *   <li>{@code application} 계층은 {@code api} 계층만 접근 가능하다.</li>
 *   <li>{@code domain} 계층은 {@code application}, {@code infrastructure} 계층만 접근 가능하다.</li>
 *   <li>{@code infrastructure} 계층은 {@code application} 계층만 접근 가능하다.</li>
 * </ul>
 *
 * <p>사용 예시:</p>
 * <pre>{@code
 * @AnalyzeClasses(packages = "kr.echoturtle.userservice",
 *                 importOptions = ImportOption.DoNotIncludeTests.class)
 * class UserServiceArchTest {
 *     @ArchTest
 *     static final ArchRule layered = LayerRules.forPackage("kr.echoturtle.userservice");
 * }
 * }</pre>
 *
 * @since v10 (900 SSoT §5.1 C2 LayerRules)
 */
public final class LayerRules {

    private LayerRules() {
    }

    /**
     * 주어진 기본 패키지 하위에서 4계층 의존성 방향 규칙을 반환한다.
     *
     * <p>계층 정의는 {@code ..api..}, {@code ..application..}, {@code ..domain..},
     * {@code ..infrastructure..} 패키지 패턴을 사용한다.</p>
     *
     * @param basePackage 분석 대상 루트 패키지 (예: {@code "kr.echoturtle.userservice"})
     * @return 4계층 의존성 방향을 강제하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.1)
     */
    public static ArchRule forPackage(String basePackage) {
        return layeredArchitecture()
                .consideringAllDependencies()
                .layer("api").definedBy("..api..")
                .layer("application").definedBy("..application..")
                .layer("domain").definedBy("..domain..")
                .layer("infrastructure").definedBy("..infrastructure..")
                .whereLayer("api").mayNotBeAccessedByAnyLayer()
                .whereLayer("application").mayOnlyBeAccessedByLayers("api")
                .whereLayer("domain").mayOnlyBeAccessedByLayers("application", "infrastructure")
                .whereLayer("infrastructure").mayOnlyBeAccessedByLayers("application")
                .as(basePackage + " — 4계층 의존성 방향 강제 (api→app→domain←infra)");
    }
}
