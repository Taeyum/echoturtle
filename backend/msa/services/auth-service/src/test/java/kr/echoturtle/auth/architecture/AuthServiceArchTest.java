package kr.echoturtle.auth.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import kr.echoturtle.common.archunitrules.LayerRules;

/**
 * auth-service 계층 의존성 방향 검증 ArchUnit 테스트.
 *
 * <p>4계층 의존성 방향(api→application→domain←infrastructure) 을 강제한다.</p>
 *
 * @since 2026-05-10
 */
@AnalyzeClasses(
        packages = "kr.echoturtle.auth",
        importOptions = ImportOption.DoNotIncludeTests.class
)
class AuthServiceArchTest {

    @ArchTest
    static final ArchRule layered = LayerRules.forPackage("kr.echoturtle.auth");
}
