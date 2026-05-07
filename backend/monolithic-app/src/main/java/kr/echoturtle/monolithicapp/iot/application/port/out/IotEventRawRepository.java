package kr.echoturtle.monolithicapp.iot.application.port.out;

import kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotEventRawDocument;

/**
 * IoT 이벤트 원본 MongoDB 저장 Port.
 *
 * <p>모든 inbound MQTT 메시지를 MongoDB {@code iot_event_raw} Time Series Collection 에
 * immutable append-only 로 저장하는 계약을 정의한다.</p>
 *
 * @since 2026-05
 */
public interface IotEventRawRepository {

    /**
     * IoT 이벤트 원본 도큐먼트를 저장한다.
     *
     * @param document 저장할 이벤트 원본 도큐먼트
     * @since 2026-05
     */
    void save(IotEventRawDocument document);
}
