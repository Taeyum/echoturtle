package kr.echoturtle.mqttbridge.arch;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import kr.echoturtle.common.archunitrules.KafkaConsumerMustVerifyCeSource;
import kr.echoturtle.common.archunitrules.NoSelfConsume;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

/**
 * mqtt-bridge-service 아키텍처 규칙 검증 테스트.
 *
 * <p>다음 규칙을 강제한다:
 * <ol>
 *   <li>3계층 의존성 방향 (application → domain ← infrastructure) — 이벤트 전용 서비스로 api 계층 없음</li>
 *   <li>Kafka self-consume 금지</li>
 *   <li>{@code @KafkaListener} 메서드의 {@code ce_source} 헤더 검증 필수</li>
 *   <li>hexagonal 경계: {@code adapter.in} 패키지가 {@code adapter.out} 을 직접 import 금지</li>
 * </ol>
 * </p>
 *
 * <p>mqtt-bridge-service 는 REST Controller 가 없는 이벤트 전용 서비스이므로
 * api 계층이 비어있다. {@link kr.echoturtle.common.archunitrules.LayerRules} 는
 * 빈 api 계층을 허용하지 않으므로, 이 서비스 전용 3계층 규칙을 직접 정의한다.</p>
 *
 * @since 2026-05-10
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.mqttbridge",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class MqttBridgeArchTest {

    private static final String BASE_PACKAGE = "kr.echoturtle.mqttbridge";

    /**
     * 3계층 의존성 방향 강제 규칙 (api 계층 없음).
     *
     * <p>mqtt-bridge-service 는 REST Controller 가 없으므로 api 계층을 제외하고
     * application → domain ← infrastructure 방향만 강제한다.</p>
     */
    @ArchTest
    static final ArchRule layeredArchitecture = layeredArchitecture()
            .consideringAllDependencies()
            .optionalLayer("application").definedBy("..application..")
            .layer("domain").definedBy("..domain..")
            .layer("infrastructure").definedBy("..infrastructure..")
            .whereLayer("application").mayNotBeAccessedByAnyLayer()
            .whereLayer("domain").mayOnlyBeAccessedByLayers("application", "infrastructure")
            .as(BASE_PACKAGE + " — 3계층 의존성 방향 강제 (application→domain←infrastructure)");

    /**
     * Kafka self-consume 금지 규칙.
     */
    @ArchTest
    static final ArchRule noSelfConsume =
            NoSelfConsume.forPackage(BASE_PACKAGE);

    /**
     * {@code @KafkaListener} 메서드의 {@code ce_source} 검증 강제 규칙.
     */
    @ArchTest
    static final ArchRule kafkaConsumerCeSource =
            KafkaConsumerMustVerifyCeSource.forPackage(BASE_PACKAGE);

    /**
     * hexagonal 경계: {@code infrastructure.mqtt} (adapter.in) 이 {@code infrastructure.kafka} (adapter.out) 을 직접 import 금지.
     *
     * <p>MQTT 인바운드 어댑터가 Kafka 아웃바운드 어댑터를 직접 참조하면 Port 추상화가 무의미해진다.
     * 반드시 domain Port 인터페이스를 통해서만 의존한다.</p>
     */
    @ArchTest
    static final ArchRule mqttAdapterMustNotAccessKafkaAdapter =
            noClasses()
                    .that().resideInAPackage("..infrastructure.mqtt..")
                    .should().accessClassesThat().resideInAPackage("..infrastructure.kafka..")
                    .as("infrastructure.mqtt(inbound adapter) 은 infrastructure.kafka(outbound adapter) 를 직접 참조할 수 없다");
}
