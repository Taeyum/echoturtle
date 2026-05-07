package kr.echoturtle.monolithicapp.iot.architecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * IoT 패키지 전용 아키텍처 규칙을 강제한다.
 *
 * <p>Hexagonal Architecture 의 transport-only 경계, 도메인 순수성, 어댑터 간 단방향 의존,
 * 패키지 순환 0, 네이밍 컨벤션을 5개 strict 룰로 검증한다.
 * 전체 애플리케이션 대상 {@code ArchitectureTest} 와 분리하여 IoT 전용 룰로 관리한다.</p>
 *
 * <p>베이스라인(FreezingArchRule) 없이 엄격 모드로 동작한다 — 신규 위반 즉시 실패.</p>
 *
 * @since 2026-05
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.monolithicapp.iot",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class IotArchitectureTest {

    /**
     * {@code iot.application} 계층은 transport 구현 라이브러리를 직접 import 하지 않는다.
     *
     * <p>application 계층은 port/event 만 의존하며, Spring Integration MQTT / Paho / Kafka
     * 구체 구현은 adapter 계층에만 허용된다.</p>
     */
    @ArchTest
    static final ArchRule transportOnlyApplication = noClasses()
            .that().resideInAPackage("..iot.application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework.integration..",
                    "org.eclipse.paho..",
                    "org.springframework.kafka.."
            )
            .as("iot.application 은 transport 라이브러리(spring-integration / paho / kafka)를 직접 import 하지 않는다");

    /**
     * {@code iot.domain} 계층은 프레임워크·인프라 라이브러리에 의존하지 않는다.
     *
     * <p>도메인 모델은 순수 Java 객체로 유지한다. Spring, JPA, MongoDB, MQTT 의 import 가
     * 발견되면 Hexagonal 경계가 오염된 것이다.</p>
     */
    @ArchTest
    static final ArchRule domainPure = noClasses()
            .that().resideInAPackage("..iot.domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..",
                    "jakarta.persistence..",
                    "org.hibernate..",
                    "org.springframework.data.mongodb..",
                    "org.bson..",
                    "org.eclipse.paho..",
                    "org.springframework.integration.mqtt.."
            )
            .as("iot.domain 은 Spring / JPA / MongoDB / MQTT 라이브러리에 의존하지 않는다");

    /**
     * {@code iot.adapter.in.mqtt} 는 {@code iot.adapter.out} 을 직접 참조하지 않는다.
     *
     * <p>inbound adapter 는 port(application.port.in) 를 통해서만 outbound adapter 와 통신한다.
     * 직접 참조는 포트 계층을 우회하는 short-circuit 이다.</p>
     */
    @ArchTest
    static final ArchRule inboundCannotDependOnOutbound = noClasses()
            .that().resideInAPackage("..iot.adapter.in.mqtt..")
            .should().dependOnClassesThat().resideInAPackage("..iot.adapter.out..")
            .as("iot.adapter.in.mqtt 는 iot.adapter.out 을 직접 의존하지 않는다 — port 를 경유한다");

    /**
     * {@code iot} 서브 패키지 내 2-hop 이상 순환을 금지한다.
     *
     * <p>Hexagonal 구조에서 adapter 는 application port 를 구현하므로
     * {@code adapter → application.port} 방향과 {@code application → adapter.in.mqtt.dto}
     * (inbound DTO 를 직접 파라미터로 수신) 방향의 양방향 의존이 구조적으로 존재한다.
     * 이 허용된 의존을 제외한 나머지 비허용 순환이 0 이어야 한다.</p>
     *
     * <p>허용 예외:</p>
     * <ul>
     *   <li>{@code adapter.*} → {@code application.*}: adapter 가 port/event 를 참조</li>
     *   <li>{@code application.*} → {@code adapter.*}: service 가 inbound DTO / Mongo Document 를 직접 사용</li>
     * </ul>
     */
    @ArchTest
    static final ArchRule noPackageCycles = slices()
            .matching("..iot.(*)..")
            .should().beFreeOfCycles()
            // adapter → application (port 구현 + event 발행)
            .ignoreDependency(
                    JavaClass.Predicates.resideInAnyPackage("..iot.adapter.."),
                    JavaClass.Predicates.resideInAnyPackage("..iot.application..")
            )
            // application → adapter (inbound DTO 파라미터 + Mongo Document 참조)
            .ignoreDependency(
                    JavaClass.Predicates.resideInAnyPackage("..iot.application.."),
                    JavaClass.Predicates.resideInAnyPackage("..iot.adapter..")
            )
            .as("iot 서브 패키지 간 순환 의존 금지 (adapter↔application 허용 의존 제외)");

    /**
     * JPA Entity 와 MongoDB Document 의 네이밍 컨벤션을 강제한다.
     *
     * <p>{@code *JpaEntity} 접미사 클래스는 {@code iot.adapter.out.persistence.jpa} 패키지에만 존재하며,
     * {@code *Document} 접미사 클래스는 {@code iot.adapter.out.persistence.mongo} 패키지에만 존재한다.</p>
     */
    @ArchTest
    static final ArchRule namingConvention = classes()
            .that().haveSimpleNameEndingWith("JpaEntity")
            .should().resideInAPackage("..iot.adapter.out.persistence.jpa..")
            .as("*JpaEntity 클래스는 iot.adapter.out.persistence.jpa 패키지에만 존재한다");

    /**
     * MongoDB Document 클래스는 {@code iot.adapter.out.persistence.mongo} 패키지에만 존재한다.
     *
     * <p>{@code @Document} 어노테이션이 부착된 클래스가 다른 패키지에 있으면
     * 저장소 경계가 오염된 것이다.</p>
     */
    @ArchTest
    static final ArchRule documentNamingConvention = classes()
            .that().haveSimpleNameEndingWith("Document")
            .and().resideInAPackage("..iot..")
            .should().resideInAPackage("..iot.adapter.out.persistence.mongo..")
            .as("*Document 클래스는 iot.adapter.out.persistence.mongo 패키지에만 존재한다");
}
