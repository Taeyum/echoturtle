package kr.echoturtle.engagement.arch;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import kr.echoturtle.common.archunitrules.KafkaConsumerMustVerifyCeSource;
import kr.echoturtle.common.archunitrules.LayerRules;
import kr.echoturtle.common.archunitrules.NoSelfConsume;

/**
 * engagement-service 아키텍처 규칙 검증 테스트.
 *
 * <ul>
 *   <li>Rule 1: 4계층 의존성 방향 강제 (api→app→domain←infra)</li>
 *   <li>Rule 5: Kafka self-consume 금지</li>
 *   <li>Rule 6: Consumer 는 ce_source 를 반드시 검증한다</li>
 * </ul>
 *
 * <p>skeleton 단계에서는 api/application/domain/infrastructure 패키지가 아직 없으므로
 * {@code allowEmptyShould(true)} 를 적용하여 미매칭 규칙을 PASS 처리한다.
 * Domain 단계(MR-2) 에서 레이어 패키지가 생기면 이 옵션을 제거한다.</p>
 *
 * @since 2026-05-11
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.engagement",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class EngagementArchTest {

    /**
     * 4계층 의존성 방향 강제 규칙.
     */
    @ArchTest
    static final ArchRule layered = LayerRules.forPackage("kr.echoturtle.engagement")
            .allowEmptyShould(true);

    /**
     * Kafka self-consume 금지 규칙.
     */
    @ArchTest
    static final ArchRule noSelfConsume = NoSelfConsume.forPackage("kr.echoturtle.engagement")
            .allowEmptyShould(true);

    /**
     * Consumer 의 ce_source 검증 강제 규칙.
     */
    @ArchTest
    static final ArchRule ceSourceVerification =
            KafkaConsumerMustVerifyCeSource.forPackage("kr.echoturtle.engagement")
                    .allowEmptyShould(true);
}
