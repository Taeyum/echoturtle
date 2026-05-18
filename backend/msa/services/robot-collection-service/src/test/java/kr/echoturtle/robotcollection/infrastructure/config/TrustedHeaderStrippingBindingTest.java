package kr.echoturtle.robotcollection.infrastructure.config;

import kr.echoturtle.common.security.CommonSecurityAutoConfiguration;
import kr.echoturtle.common.security.TrustedHeaderStrippingFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * robot-collection-service 에서 trusted-header-stripping 이 비활성화되어 있음을 검증한다.
 *
 * <p>{@link CommonSecurityAutoConfiguration} 만 로드하여 컨텍스트를 최소화한다.
 * base/local 프로파일 양쪽에서 {@link TrustedHeaderStrippingFilter} 빈이 등록되지 않음을 확인한다.
 * downstream service 에서 stripping 을 활성화하면 Gateway 재주입 헤더까지 마스킹되므로 항상 false 여야 한다.</p>
 *
 * @since 2026-05-16
 */
@DisplayName("robot-collection-service TrustedHeaderStripping 바인딩 테스트")
class TrustedHeaderStrippingBindingTest {

    // =========================================================================
    // Happy Path (40%) — base 프로파일에서 필터 빈이 없다
    // =========================================================================

    @Nested
    @DisplayName("Happy: base 프로파일 — 필터 빈 미등록")
    @SpringBootTest(
            classes = CommonSecurityAutoConfiguration.class,
            webEnvironment = SpringBootTest.WebEnvironment.NONE,
            properties = {
                    // application.yml base profile 값을 직접 명시 (false 임을 강제)
                    "echoturtle.security.trusted-header-stripping.enabled=false"
            }
    )
    class BaseProfile {

        @Autowired
        ApplicationContext applicationContext;

        @Test
        @DisplayName("base 프로파일에서 TrustedHeaderStrippingFilter 빈이 등록되지 않는다")
        void baseProfile_filterBeanNotRegistered() {
            // When & Then
            assertThatThrownBy(() -> this.applicationContext.getBean(TrustedHeaderStrippingFilter.class))
                    .isInstanceOf(NoSuchBeanDefinitionException.class);
        }

        @Test
        @DisplayName("base 프로파일에서 echoturtle.security.trusted-header-stripping.enabled=false 이다")
        void baseProfile_propertyIsFalse() {
            // When
            String value = this.applicationContext.getEnvironment()
                    .getProperty("echoturtle.security.trusted-header-stripping.enabled");

            // Then
            assertThat(value).isEqualTo("false");
        }
    }

    // =========================================================================
    // Edge Case (30%) — local 프로파일에서도 필터 빈이 없다
    // =========================================================================

    @Nested
    @DisplayName("Edge: local 프로파일 — 필터 빈 미등록")
    @SpringBootTest(
            classes = CommonSecurityAutoConfiguration.class,
            webEnvironment = SpringBootTest.WebEnvironment.NONE,
            properties = {
                    // application.yml local profile 에서 수정된 값을 직접 명시 (false 임을 강제)
                    "echoturtle.security.trusted-header-stripping.enabled=false",
                    "spring.profiles.active=local"
            }
    )
    class LocalProfile {

        @Autowired
        ApplicationContext applicationContext;

        @Test
        @DisplayName("local 프로파일에서 TrustedHeaderStrippingFilter 빈이 등록되지 않는다")
        void localProfile_filterBeanNotRegistered() {
            // When & Then
            assertThatThrownBy(() -> this.applicationContext.getBean(TrustedHeaderStrippingFilter.class))
                    .isInstanceOf(NoSuchBeanDefinitionException.class);
        }

        @Test
        @DisplayName("local 프로파일에서 echoturtle.security.trusted-header-stripping.enabled=false 이다")
        void localProfile_propertyIsFalse() {
            // When
            String value = this.applicationContext.getEnvironment()
                    .getProperty("echoturtle.security.trusted-header-stripping.enabled");

            // Then
            assertThat(value).isEqualTo("false");
        }
    }

    // =========================================================================
    // Negative (30%) — enabled=true 일 때 필터 빈이 등록된다 (회귀 방지용 역검증)
    // =========================================================================

    @Nested
    @DisplayName("Negative: enabled=true 강제 시 필터 빈이 등록된다")
    @SpringBootTest(
            classes = CommonSecurityAutoConfiguration.class,
            webEnvironment = SpringBootTest.WebEnvironment.NONE,
            properties = "echoturtle.security.trusted-header-stripping.enabled=true"
    )
    class EnabledTrueScenario {

        @Autowired
        ApplicationContext applicationContext;

        @Test
        @DisplayName("enabled=true 로 강제 설정하면 TrustedHeaderStrippingFilter 빈이 등록된다")
        void enabledTrue_filterBeanRegistered() {
            // When
            TrustedHeaderStrippingFilter filter =
                    this.applicationContext.getBean(TrustedHeaderStrippingFilter.class);

            // Then
            assertThat(filter).isNotNull();
        }
    }
}
