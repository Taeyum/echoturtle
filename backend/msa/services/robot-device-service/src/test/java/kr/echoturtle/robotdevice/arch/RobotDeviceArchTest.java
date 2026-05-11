package kr.echoturtle.robotdevice.arch;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import kr.echoturtle.common.archunitrules.KafkaConsumerMustVerifyCeSource;
import kr.echoturtle.common.archunitrules.LayerRules;
import kr.echoturtle.common.archunitrules.NoSelfConsume;

/**
 * robot-device-service 아키텍처 규칙 검증 테스트.
 *
 * <ul>
 *   <li>Rule 1: 4계층 의존성 방향 강제 (api→app→domain←infra)</li>
 *   <li>Rule 5: Kafka self-consume 금지</li>
 *   <li>Rule 6: Consumer 는 ce_source 를 반드시 검증한다</li>
 * </ul>
 *
 * @since 2026-05-10
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.robotdevice",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class RobotDeviceArchTest {

    /**
     * 4계층 의존성 방향 강제 규칙.
     */
    @ArchTest
    static final ArchRule layered = LayerRules.forPackage("kr.echoturtle.robotdevice");

    /**
     * Kafka self-consume 금지 규칙.
     */
    @ArchTest
    static final ArchRule noSelfConsume = NoSelfConsume.forPackage("kr.echoturtle.robotdevice");

    /**
     * Consumer 의 ce_source 검증 강제 규칙.
     */
    @ArchTest
    static final ArchRule ceSourceVerification =
            KafkaConsumerMustVerifyCeSource.forPackage("kr.echoturtle.robotdevice");
}
