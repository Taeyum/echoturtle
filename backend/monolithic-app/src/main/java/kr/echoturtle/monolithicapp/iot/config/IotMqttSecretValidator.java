package kr.echoturtle.monolithicapp.iot.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * prod 프로파일에서 운영 환경 부적합 MQTT credential 사용 시 부팅을 즉시 차단한다.
 *
 * <p>다음 조건 중 하나라도 해당하면 {@link IllegalStateException}을 던져 ApplicationContext 초기화를 실패시킨다:</p>
 * <ul>
 *   <li>{@code iot.mqtt.username} 또는 {@code iot.mqtt.password}가 null인 경우</li>
 *   <li>credential 값이 {@link #FORBIDDEN_VALUES}에 포함된 경우</li>
 * </ul>
 * <p>dev / test 프로파일에서는 Bean 자체가 등록되지 않으므로 검증이 수행되지 않는다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class IotMqttSecretValidator {

    /** 운영 환경 진입 불가 credential 값 목록 */
    private static final Set<String> FORBIDDEN_VALUES = Set.of(
            "iot-server-secret",
            "guest",
            ""
    );

    private final IotMqttProperties properties;

    /**
     * {@code iot.mqtt} credential 이 운영 환경에 적합한지 검증한다.
     *
     * <p>ApplicationContext refresh 이후 호출된다. 검증 실패 시 서버를 시작하지 않는다.</p>
     *
     * @throws IllegalStateException credential 이 null 이거나 금지 값에 해당하는 경우
     * @since 2026-05
     */
    @PostConstruct
    public void validate() {
        final String username = this.properties.username();
        final String password = this.properties.password();

        if (username == null || password == null
                || FORBIDDEN_VALUES.contains(username)
                || FORBIDDEN_VALUES.contains(password)) {
            throw new IllegalStateException(
                    "iot.mqtt credential 이 기본값/공백입니다 — prod 프로파일에서는 반드시 교체해야 합니다. " +
                    "환경변수 IOT_MQTT_USERNAME, IOT_MQTT_PASSWORD 를 설정하세요.");
        }

        log.info("iot.mqtt credential 검증 완료: username={}", username);
    }
}
