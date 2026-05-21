package kr.echoturtle.common.infra;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * Mongo 공통 설정을 자동 등록하는 Spring Boot auto-configuration.
 *
 * <p>다음 조건이 모두 충족될 때 활성화된다.</p>
 * <ol>
 *   <li>{@code spring-data-mongodb} 가 classpath 에 존재한다.</li>
 *   <li>서비스가 {@code echoturtle.common.infra.mongo.enabled=true} 를 명시적으로 선언한다 (opt-in).</li>
 * </ol>
 *
 * <p>MongoDB 를 사용하는 서비스는 {@code echoturtle.common.infra.mongo.enabled=true} 를
 * 설정 파일에 명시하여 활성화한다. 해당 프로퍼티가 없으면 기본 비활성화되므로,
 * MongoDB 를 쓰지 않는 서비스가 별도 opt-out 설정을 추가할 필요가 없다.</p>
 *
 * @since 2026-05-10
 */
@AutoConfiguration(after = {MongoAutoConfiguration.class, MongoDataAutoConfiguration.class})
@ConditionalOnClass(name = "org.springframework.data.mongodb.core.MongoTemplate")
@ConditionalOnProperty(
        prefix = "echoturtle.common.infra.mongo",
        name = "enabled",
        havingValue = "true"
)
@Import({MongoCustomConversionsConfig.class, MongoIndexInitializer.class})
public class CommonInfraMongoAutoConfiguration {
}
