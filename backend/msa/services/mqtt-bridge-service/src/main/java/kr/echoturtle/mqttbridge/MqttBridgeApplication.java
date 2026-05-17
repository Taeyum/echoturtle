package kr.echoturtle.mqttbridge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * mqtt-bridge-service 스프링 부트 애플리케이션 진입점.
 *
 * <p>MQTT broker (EMQX) 와 Kafka 사이의 양방향 이벤트 bridge 역할을 수행한다.
 * 로봇 업링크(MQTT → Kafka) 와 명령 다운링크(Kafka → MQTT) 두 방향을 모두 담당한다.</p>
 *
 * <p>본 서비스는 DB / MongoDB 를 사용하지 않으나 transitive 의존성
 * (common-event → spring-boot-starter-data-jpa / common-infra → spring-boot-starter-data-mongodb)
 * 으로 인해 JPA / Mongo autoconfigure 가 trigger 되어 datasource / mongo URI 부재로 기동 또는
 * health check 가 실패한다. 명시적으로 JDBC / JPA / Mongo autoconfigure 를 제외한다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootApplication(exclude = {
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        HibernateJpaAutoConfiguration.class,
        MongoAutoConfiguration.class,
        MongoDataAutoConfiguration.class
})
@EnableDiscoveryClient
@EnableScheduling
public class MqttBridgeApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args JVM 실행 인자
     */
    public static void main(final String[] args) {
        SpringApplication.run(MqttBridgeApplication.class, args);
    }
}
