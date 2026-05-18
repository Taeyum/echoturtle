package kr.echoturtle.user.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * user-service 보안 관련 설정 프로퍼티.
 *
 * <p>SUPER_ADMIN bootstrap email 목록을 외부 설정으로 주입받는다.
 * V007 Flyway 마이그레이션에서 이 목록과 매칭하는 email 을 가진 ADMIN 사용자를 SUPER_ADMIN 으로 승격한다.
 * 임의 자동 승격 규칙(예: "첫 번째 ADMIN") 은 절대 사용하지 않는다.</p>
 *
 * <p>설정 예시:</p>
 * <pre>
 * echoturtle:
 *   security:
 *     super-admin-bootstrap-emails:
 *       - "cso@echoturtle.kr"
 * </pre>
 *
 * @param superAdminBootstrapEmails SUPER_ADMIN 으로 승격할 email 목록 (빈 목록이면 승격 없음)
 * @since 2026-05-19
 */
@ConfigurationProperties(prefix = "echoturtle.security")
public record EchoTurtleSecurityProperties(
        List<String> superAdminBootstrapEmails
) {

    /**
     * 기본 생성자 — superAdminBootstrapEmails 가 null 이면 빈 목록으로 초기화한다.
     *
     * @param superAdminBootstrapEmails SUPER_ADMIN 승격 email 목록 (null 허용 — 빈 목록으로 정규화)
     */
    public EchoTurtleSecurityProperties {
        if (superAdminBootstrapEmails == null) {
            superAdminBootstrapEmails = List.of();
        }
    }
}
