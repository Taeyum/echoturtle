package kr.echoturtle.notification;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import kr.echoturtle.common.archunitrules.KafkaConsumerMustVerifyCeSource;
import kr.echoturtle.common.archunitrules.LayerRules;
import kr.echoturtle.common.archunitrules.NoSelfConsume;

/**
 * notification-service 레이어 아키텍처 baseline 룰.
 *
 * <p>Story 03/05 에서 도메인 / API / Kafka consumer / Web Push sender 가 이전되기 전 baseline 을 강제한다.
 * 후속 Story 의 코드가 layered 의존 방향을 어기면 본 룰이 실패하도록 guardrail 을 설정한다.</p>
 *
 * <ul>
 *   <li>Rule 1: 4계층 의존성 방향 강제 (api → application → domain ← infrastructure)</li>
 *   <li>Rule 5: Kafka self-consume 금지</li>
 *   <li>Rule 6: Consumer 는 ce_source 를 반드시 검증한다</li>
 * </ul>
 *
 * @since 2026-05-16
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.notification",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class NotificationServiceArchitectureTest {

    /**
     * 4계층 의존성 방향 강제 규칙.
     *
     * <p>baseline 시점에는 패키지가 비어 있으므로 {@code allowEmptyShould(true)} 를 적용한다.
     * Story 03/05 에서 도메인 코드가 추가되면 실질적인 의존 방향 위반을 차단한다.</p>
     */
    @ArchTest
    static final ArchRule layered = LayerRules.forPackage("kr.echoturtle.notification")
            .allowEmptyShould(true);

    /**
     * Kafka self-consume 금지 규칙.
     */
    @ArchTest
    static final ArchRule noSelfConsume =
            NoSelfConsume.forPackage("kr.echoturtle.notification").allowEmptyShould(true);

    /**
     * Consumer 의 ce_source 검증 강제 규칙.
     */
    @ArchTest
    static final ArchRule ceSourceVerification =
            KafkaConsumerMustVerifyCeSource.forPackage("kr.echoturtle.notification")
                    .allowEmptyShould(true);
}
