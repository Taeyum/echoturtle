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
 * <p>api 계층은 Stage 3 (Controller 구현) 전까지 미존재 — allowEmptyShould 로 완화.</p>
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
     *
     * <p>api 계층 미구현 시에도 검사를 통과할 수 있도록 allowEmptyShould 를 허용한다.</p>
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
