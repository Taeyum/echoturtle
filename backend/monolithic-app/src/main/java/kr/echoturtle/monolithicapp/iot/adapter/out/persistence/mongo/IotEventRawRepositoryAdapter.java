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
     * IoT 이벤트 원본 도큐먼트를 MongoDB Time Series collection 에 저장한다.
     *
     * <p>Time Series collection 은 update 동작이 제한적이므로 {@code insert} 를 사용한다.
     * Spring Data Mongo 의 {@code save} 는 엔티티 id 가 not-null 인 경우 update 시도를
     * 동반하여 Time Series 환경에서 실패할 수 있다.</p>
     *
     * @param document 저장할 이벤트 원본 도큐먼트
     * @since 2026-05
     */
    @Override
    public void save(final IotEventRawDocument document) {
        this.mongoRepository.insert(document);
    }
}
