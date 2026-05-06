package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.error;

import kr.echoturtle.monolithicapp.iot.observability.IotMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.stereotype.Component;

/**
 * Spring Integration errorChannel 의 IoT MQTT 단일 진입점.
 *
 * <p>MQTT 파이프라인에서 처리되지 않은 예외를 수신하여
 * {@code iot_processing_failed_total} 메트릭 카운터를 증가시키고 분류 로그를 남긴다.</p>
 *
 * <p>분류 기준:</p>
 * <ul>
 *   <li>원인이 명확히 식별된 예외 — {@code info} 레벨 로그 + 해당 카운터 증가</li>
 *   <li>미분류 예외 — {@code warn} 레벨 로그 + {@code stage=transport} 카운터 증가</li>
 * </ul>
 *
 * <p>후속 Wave 에서 {@code InvalidMqttPayloadException} / {@code UnsupportedMqttTopicException}
 * 분류 처리가 추가될 예정이다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IotMqttErrorHandler {

    private static final String STAGE_TRANSPORT = "transport";

    private final IotMetrics metrics;

    /**
     * Spring Integration errorChannel 메시지를 수신하여 메트릭 카운터를 증가시키고 로그를 남긴다.
     *
     * <p>원인 예외가 null 인 경우에도 미분류({@code stage=transport}) 로 처리한다.</p>
     *
     * @param errorMessage Spring Integration 에러 메시지 ({@link MessagingException} 페이로드)
     * @since 2026-05
     */
    @ServiceActivator(inputChannel = "errorChannel")
    public void onError(final Message<MessagingException> errorMessage) {
        final MessagingException messagingException = errorMessage.getPayload();
        final Throwable cause = messagingException.getCause();

        if (cause == null) {
            this.metrics.incProcessingFailed("unknown", STAGE_TRANSPORT);
            log.warn("iot.mqtt.error 원인 없는 MessagingException: message={}", messagingException.getMessage());
            return;
        }

        this.metrics.incProcessingFailed("unknown", STAGE_TRANSPORT);
        log.warn("iot.mqtt.error 미분류 예외: causeType={}, message={}",
                cause.getClass().getName(), cause.getMessage(), cause);
    }
}
