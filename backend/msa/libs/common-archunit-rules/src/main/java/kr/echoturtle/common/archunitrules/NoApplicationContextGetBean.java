package kr.echoturtle.common.archunitrules;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * {@code ApplicationContext.getBean()} 런타임 호출을 금지하는 ArchUnit rule을 제공한다.
 *
 * <p>v10 900 SSoT §5.2.3 Rule 7 (NO_APPLICATION_CONTEXT_GETBEAN) 기반 신규 작성.</p>
 *
 * <p>{@code ApplicationContext.getBean()}을 사용한 런타임 의존성 조회는
 * ArchUnit 정적 검증을 우회하고, 컴파일 타임 의존성 그래프를 불투명하게 만든다.
 * 생성자 주입 또는 {@code @Lookup}을 사용해야 한다.</p>
 *
 * <p>허용 예외: Spring Boot auto-configuration 내부 프레임워크 클래스.
 * {@code SpringBootApplication}, {@code AutoConfiguration} 접미사 클래스는 제외한다.</p>
 *
 * @since v10 (900 SSoT §5.2.3 Rule 7 C2 NoApplicationContextGetBean)
 */
public final class NoApplicationContextGetBean {

    private static final String APPLICATION_CONTEXT =
            "org.springframework.context.ApplicationContext";
    private static final String BEAN_FACTORY =
            "org.springframework.beans.factory.BeanFactory";

    private NoApplicationContextGetBean() {
    }

    /**
     * 주어진 기본 패키지 하위에서 {@code ApplicationContext.getBean()} 호출 금지 규칙을 반환한다.
     *
     * <p>{@code SpringBootApplication} 및 {@code AutoConfiguration} 접미사 클래스는
     * 프레임워크 내부 패턴으로 예외 처리한다.</p>
     *
     * @param basePackage 분석 대상 루트 패키지 (예: {@code "kr.echoturtle.engagementservice"})
     * @return {@code ApplicationContext.getBean()} 호출을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.2.3 Rule 7)
     */
    public static ArchRule forPackage(String basePackage) {
        return noClasses()
                .that().resideInAPackage(basePackage + "..")
                .and(notFrameworkClass())
                .should().callMethodWhere(getBeanCallPredicate())
                .because("900 §5.2.3 Rule 7: ApplicationContext.getBean() 런타임 호출은 "
                        + "ArchUnit 정적 검증을 우회한다. 생성자 주입 또는 @Lookup 사용.")
                .as(basePackage + " — ApplicationContext.getBean() 런타임 호출 금지 (NO_APPLICATION_CONTEXT_GETBEAN)");
    }

    /**
     * 주어진 기본 패키지 하위에서 {@code ApplicationContext.getBean()} 호출 금지 규칙을 반환한다.
     *
     * <p>추가 예외 클래스 단순 이름을 지정하여 허용 목록을 확장할 수 있다.</p>
     *
     * @param basePackage        분석 대상 루트 패키지
     * @param allowedSimpleNames 예외 허용할 클래스 단순 이름 배열
     * @return {@code ApplicationContext.getBean()} 호출을 금지하는 {@link ArchRule}
     * @since v10 (900 SSoT §5.2.3 Rule 7)
     */
    public static ArchRule forPackageWithExceptions(String basePackage, String... allowedSimpleNames) {
        return noClasses()
                .that().resideInAPackage(basePackage + "..")
                .and(notFrameworkClass())
                .and(notInAllowedNames(allowedSimpleNames))
                .should().callMethodWhere(getBeanCallPredicate())
                .because("900 §5.2.3 Rule 7: ApplicationContext.getBean() 런타임 호출 금지.")
                .as(basePackage + " — ApplicationContext.getBean() 런타임 호출 금지 (예외 허용 포함)");
    }

    /**
     * {@code ApplicationContext.getBean()} 또는 {@code BeanFactory.getBean()} 호출을 감지하는
     * {@link DescribedPredicate}를 반환한다.
     *
     * <p>FQN 직접 비교 대신 {@code isAssignableTo(String)} 으로 타입 계층 전체를 검사하므로
     * {@code GenericApplicationContext}, {@code AnnotationConfigApplicationContext},
     * {@code AnnotationConfigServletWebServerApplicationContext} 등
     * 구체 클래스를 통한 호출도 감지한다.</p>
     *
     * @return {@code getBean} 호출 감지 프레디케이트
     */
    private static DescribedPredicate<JavaMethodCall> getBeanCallPredicate() {
        return new DescribedPredicate<>("call ApplicationContext.getBean() or BeanFactory.getBean()") {
            @Override
            public boolean test(JavaMethodCall methodCall) {
                JavaClass owner = methodCall.getTarget().getOwner();
                String methodName = methodCall.getTarget().getName();
                return "getBean".equals(methodName)
                        && (owner.isAssignableTo(APPLICATION_CONTEXT)
                                || owner.isAssignableTo(BEAN_FACTORY));
            }
        };
    }

    /**
     * Spring Boot 프레임워크 자체 클래스를 예외로 처리하는 프레디케이트를 반환한다.
     *
     * @return 프레임워크 클래스를 제외하는 {@link DescribedPredicate}
     */
    private static DescribedPredicate<JavaClass> notFrameworkClass() {
        return new DescribedPredicate<>("is not SpringBootApplication or AutoConfiguration class") {
            @Override
            public boolean test(JavaClass javaClass) {
                String simpleName = javaClass.getSimpleName();
                return !simpleName.endsWith("SpringBootApplication")
                        && !simpleName.endsWith("AutoConfiguration");
            }
        };
    }

    /**
     * 허용 목록에 포함된 단순 클래스명을 예외로 처리하는 프레디케이트를 반환한다.
     *
     * @param allowedSimpleNames 허용할 단순 클래스 이름 배열
     * @return 허용 목록 클래스를 제외하는 {@link DescribedPredicate}
     */
    private static DescribedPredicate<JavaClass> notInAllowedNames(String[] allowedSimpleNames) {
        return new DescribedPredicate<>("is not in allowed simple names") {
            @Override
            public boolean test(JavaClass javaClass) {
                for (String name : allowedSimpleNames) {
                    if (javaClass.getSimpleName().equals(name)) {
                        return false;
                    }
                }
                return true;
            }
        };
    }
}
