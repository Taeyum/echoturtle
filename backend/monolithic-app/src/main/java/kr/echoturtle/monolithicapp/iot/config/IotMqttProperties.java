package kr.echoturtle.monolithicapp.iot.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * IoT MQTT 연결 설정 Properties — {@code iot.mqtt.*} prefix 에 바인딩된다.
 *
 * <p>EMQX 5.6.x 에 연결. broker URI 변경 시 코드 수정 없이 환경변수로 교체 가능하도록 격리한다.</p>
 *
 * @since 2026-05
 */
@Validated
@ConfigurationProperties(prefix = "iot.mqtt")
public record IotMqttProperties(

        @NotBlank
        String brokerUri,

        @NotBlank
        String username,

        @NotBlank
        String password,

        @NotBlank
        String clientIdPrefix,

        @Min(0)
        int defaultQos,

        @Min(1)
        int keepAliveIntervalSeconds,

        boolean cleanStart,

        boolean automaticReconnect,

        @Min(1)
        int connectionTimeoutSeconds

) {
}
