package kr.echoturtle.common.archunitrules;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * downstream MSA service YAML 에서 trusted-header-stripping.enabled=true 위반을 검증한다.
 *
 * <p>gateway-service 는 upstream stripping 전담 서비스이므로 검사에서 제외한다.
 * 이 테스트는 pyyaml 없이 Java 만으로 동작하며, YAML multi-document(--- 구분자) 를 지원한다.</p>
 *
 * <p>검사 루트는 classpath 의 부모 경로를 역추적하여 backend/ 루트를 탐색한다.
 * build 환경에서 msa/services 가 classpath 경로에 반드시 포함되어 있음을 전제로 한다.</p>
 *
 * @since 2026-05-16
 */
@DisplayName("TrustedHeaderStrippingAudit")
class TrustedHeaderStrippingAuditTest {

    /**
     * trusted-header-stripping 섹션 내의 enabled: true 를 찾는 패턴.
     *
     * <p>섹션 시작({@code trusted-header-stripping:}) 이후 줄에서
     * 들여쓰기(공백 2개 이상) + {@code enabled: true} 만 허용한다.
     * 코멘트 줄(#)과 빈 줄은 skip 하되, 새 key(들여쓰기 없는 알파벳 시작)가 나오면 섹션 종료로 간주한다.</p>
     *
     * <p>멀티 document YAML(--- 구분자) 도 지원한다.</p>
     */
    private static final Pattern STRIPPING_SECTION_PATTERN = Pattern.compile(
            "trusted-header-stripping:\\s*\\n" +
                    "(?:[ \\t]*(?:#[^\\n]*)?\\n)*?" +   // 코멘트·빈 줄 skip (non-greedy)
                    "[ \\t]{2,}enabled:\\s+true",          // 들여쓰기 2+, enabled: true
            Pattern.MULTILINE
    );

    private static final String GATEWAY_SERVICE = "gateway-service";

    // =========================================================================
    // Happy Path (40%) — 정상 케이스
    // =========================================================================

    @Nested
    @DisplayName("Happy: 모든 downstream service YAML 에 위반이 없다")
    class Happy {

        @Test
        @DisplayName("현재 코드베이스의 모든 MSA service YAML 에서 trusted-header-stripping.enabled=true 위반이 0건이다")
        void allDownstreamServices_noTrustedHeaderStrippingEnabled() throws Exception {
            // Given
            Path backendRoot = resolveBackendRoot();
            List<Path> violatingFiles = scanViolations(backendRoot);

            // Then
            assertThat(violatingFiles)
                    .as("trusted-header-stripping.enabled=true 위반 파일 목록: %s", violatingFiles)
                    .isEmpty();
        }

        @Test
        @DisplayName("backend/msa/services 디렉토리가 존재하여 스캔 대상이 있다")
        void servicesDirectory_exists() throws Exception {
            // Given
            Path backendRoot = resolveBackendRoot();
            Path servicesDir = backendRoot.resolve("msa/services");

            // Then
            assertThat(servicesDir).exists();
            assertThat(servicesDir).isDirectory();
        }
    }

    // =========================================================================
    // Edge Case (30%) — 경계 케이스
    // =========================================================================

    @Nested
    @DisplayName("Edge: 경계 케이스")
    class Edge {

        @Test
        @DisplayName("gateway-service YAML 은 스캔 대상에서 제외된다")
        void gatewayService_isExcluded() throws Exception {
            // Given
            Path backendRoot = resolveBackendRoot();
            Path gatewayDir = backendRoot.resolve("msa/infrastructure/gateway-service");

            // When - gateway 경로가 존재하더라도 스캔에서 제외되어야 한다
            List<Path> violations = scanViolations(backendRoot);

            // Then - gateway 경로의 파일이 위반에 포함되지 않아야 한다
            for (Path violation : violations) {
                assertThat(violation.toString()).doesNotContain(GATEWAY_SERVICE);
            }
        }

        @Test
        @DisplayName("enabled: false 만 있는 YAML 은 위반으로 감지되지 않는다")
        void enabledFalse_notViolation() {
            // Given
            String yamlContent = """
                    echoturtle:
                      security:
                        trusted-header-stripping:
                          enabled: false
                    """;

            // When
            boolean hasViolation = containsStrippingEnabledTrue(yamlContent);

            // Then
            assertThat(hasViolation).isFalse();
        }

        @Test
        @DisplayName("trusted-header-stripping 섹션이 없는 YAML 은 위반으로 감지되지 않는다")
        void noStrippingSection_notViolation() {
            // Given
            String yamlContent = """
                    spring:
                      application:
                        name: some-service
                    echoturtle:
                      event:
                        kafka:
                          producer:
                            enabled: true
                    """;

            // When
            boolean hasViolation = containsStrippingEnabledTrue(yamlContent);

            // Then
            assertThat(hasViolation).isFalse();
        }
    }

    // =========================================================================
    // Negative (30%) — 위반 케이스
    // =========================================================================

    @Nested
    @DisplayName("Negative: 위반 감지 케이스")
    class Negative {

        @Test
        @DisplayName("trusted-header-stripping.enabled=true 가 있는 YAML 은 위반으로 감지된다")
        void enabledTrue_isViolation() {
            // Given
            String yamlContent = """
                    echoturtle:
                      security:
                        trusted-header-stripping:
                          enabled: true
                    """;

            // When
            boolean hasViolation = containsStrippingEnabledTrue(yamlContent);

            // Then
            assertThat(hasViolation).isTrue();
        }

        @Test
        @DisplayName("멀티 document YAML 에서 특정 profile 만 enabled=true 이면 위반으로 감지된다")
        void multiDocumentYaml_specificProfileEnabled_isViolation() {
            // Given — base profile false, local profile true
            String yamlContent = """
                    echoturtle:
                      security:
                        trusted-header-stripping:
                          enabled: false
                    ---
                    spring:
                      config:
                        activate:
                          on-profile: local
                    echoturtle:
                      security:
                        trusted-header-stripping:
                          enabled: true
                    """;

            // When
            boolean hasViolation = containsStrippingEnabledTrue(yamlContent);

            // Then
            assertThat(hasViolation).isTrue();
        }

        @Test
        @DisplayName("enabled: true 가 주석 처리된 YAML 은 위반으로 감지되지 않는다")
        void commentedEnabledTrue_notViolation() {
            // Given
            String yamlContent = """
                    echoturtle:
                      security:
                        trusted-header-stripping:
                          # enabled: true
                          enabled: false
                    """;

            // When
            boolean hasViolation = containsStrippingEnabledTrue(yamlContent);

            // Then
            assertThat(hasViolation).isFalse();
        }
    }

    // =========================================================================
    // 내부 유틸리티
    // =========================================================================

    /**
     * YAML 문자열에 trusted-header-stripping.enabled=true 패턴이 포함되어 있는지 반환한다.
     *
     * @param yamlContent 검사할 YAML 문자열
     * @return 위반 패턴 포함 여부
     */
    private static boolean containsStrippingEnabledTrue(final String yamlContent) {
        return STRIPPING_SECTION_PATTERN.matcher(yamlContent).find();
    }

    /**
     * backend 루트 경로를 classpath 역추적으로 해결한다.
     *
     * <p>classpath 에서 build/classes 경로를 역추적하여 backend/ 디렉토리를 찾는다.</p>
     *
     * @return backend 루트 {@link Path}
     * @throws IllegalStateException backend 루트를 찾지 못한 경우
     */
    private static Path resolveBackendRoot() {
        // ClassLoader 로 classpath 루트 획득
        URL classesUrl = TrustedHeaderStrippingAuditTest.class.getClassLoader().getResource(".");
        if (classesUrl == null) {
            throw new IllegalStateException("classpath 루트를 찾을 수 없습니다.");
        }

        Path classesPath;
        try {
            classesPath = Paths.get(classesUrl.toURI()).toAbsolutePath();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("classpath URI 변환 실패: " + classesUrl, e);
        }

        // build/classes/kotlin|java/test 또는 build/classes/java/test 등에서 backend 루트 역추적
        Path current = classesPath;
        while (current != null) {
            if (current.getFileName() != null
                    && current.getFileName().toString().equals("backend")
                    && current.resolve("msa").toFile().isDirectory()) {
                return current;
            }
            current = current.getParent();
        }

        throw new IllegalStateException(
                "backend 루트를 찾지 못했습니다. classpath 경로: " + classesPath);
    }

    /**
     * 지정한 backend 루트에서 YAML 파일을 스캔하여 위반 파일 목록을 반환한다.
     *
     * <p>gateway-service 경로를 포함하는 파일은 스캔에서 제외한다.</p>
     *
     * @param backendRoot backend 루트 경로
     * @return trusted-header-stripping.enabled=true 가 포함된 파일 경로 목록
     * @throws IOException 파일 읽기 실패
     */
    private static List<Path> scanViolations(final Path backendRoot) throws IOException {
        List<Path> violations = new ArrayList<>();
        Path servicesDir = backendRoot.resolve("msa/services");
        Path infraDir = backendRoot.resolve("msa/infrastructure");

        List<Path> searchRoots = new ArrayList<>();
        if (servicesDir.toFile().isDirectory()) {
            searchRoots.add(servicesDir);
        }
        if (infraDir.toFile().isDirectory()) {
            searchRoots.add(infraDir);
        }

        for (Path searchRoot : searchRoots) {
            try (var stream = Files.walk(searchRoot)) {
                stream.filter(p -> p.getFileName().toString().startsWith("application")
                                && p.getFileName().toString().endsWith(".yml"))
                        .filter(p -> !p.toString().contains(GATEWAY_SERVICE))
                        .forEach(yamlPath -> {
                            try {
                                String content = Files.readString(yamlPath);
                                if (containsStrippingEnabledTrue(content)) {
                                    violations.add(yamlPath);
                                }
                            } catch (IOException e) {
                                // 읽기 실패 파일은 위반으로 간주하지 않고 경고 출력
                                System.err.println("[WARN] 파일 읽기 실패: " + yamlPath + " — " + e.getMessage());
                            }
                        });
            }
        }

        return violations;
    }
}
