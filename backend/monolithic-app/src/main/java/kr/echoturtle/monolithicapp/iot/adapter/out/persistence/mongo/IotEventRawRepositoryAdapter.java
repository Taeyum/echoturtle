package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo;

import kr.echoturtle.monolithicapp.iot.application.port.out.IotEventRawRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * IoT 이벤트 원본 MongoDB 저장 Port 구현체.
 *
 * @since 2026-05
 */
@Repository
@RequiredArgsConstructor
public class IotEventRawRepositoryAdapter implements IotEventRawRepository {

    private final IotEventRawMongoRepository mongoRepository;

    /**
     * IoT 이벤트 원본 도큐먼트를 MongoDB 에 저장한다.
     *
     * @param document 저장할 이벤트 원본 도큐먼트
     * @since 2026-05
     */
    @Override
    public void save(final IotEventRawDocument document) {
        this.mongoRepository.save(document);
    }
}
