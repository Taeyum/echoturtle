package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.UUID;

/**
 * IoT 이벤트 원본 MongoDB Spring Data Repository.
 *
 * <p>{@code iot_event_raw} 컬렉션에 대한 기본 CRUD 를 제공한다.</p>
 *
 * @since 2026-05
 */
public interface IotEventRawMongoRepository extends MongoRepository<IotEventRawDocument, UUID> {
}
