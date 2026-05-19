package kr.echoturtle.auth.infrastructure.config;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA repository + entity 베이스 패키지 명시.
 *
 * <p>MongoDB/Redis 등 다른 Spring Data 스토어가 클래스패스에 존재할 때 자동 분류 실패로
 * {@code JpaRepository} 가 bean 등록되지 않는 사례 (예: {@code RefreshTokenFamilyRepository}
 * 미발견 → {@code AdminRefreshTokenRevokeService} Unsatisfied) 를 차단한다.</p>
 *
 * <p>{@link EnableJpaRepositories#basePackages} 로 repository 패키지를 명시하면
 * Spring Data 가 entity 도 같은 base 에서 찾으려 하므로, {@code @EntityScan} 으로
 * 명시 패키지를 함께 지정한다. {@code AuthServiceApplication} 에 두지 않고 별도
 * {@code @Configuration} 으로 분리한 이유는 main class 에 두면 {@code @WebMvcTest}
 * 슬라이스 환경에서 {@code entityManagerFactory} 가 자동 요구되어 슬라이스 테스트가
 * 깨지기 때문이다.</p>
 *
 * @since 2026-05-19
 */
@Configuration
@EnableJpaRepositories(basePackages = "kr.echoturtle.auth.infrastructure.persistence")
@EntityScan(basePackages = "kr.echoturtle.auth.domain")
public class JpaRepositoriesConfig {
}
