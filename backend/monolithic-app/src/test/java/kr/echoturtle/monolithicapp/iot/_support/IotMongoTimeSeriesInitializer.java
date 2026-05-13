package kr.echoturtle.monolithicapp.iot._support;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.MongoDBContainer;

import java.util.List;

/**
 * IT 시작 시 {@code iot_event_raw} Time Series collection 을 사전 생성한다.
 *
 * <p>{@link kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo.IotMongoCollectionInitializer}
 * 가 {@code ApplicationStartedEvent} 시점에 collection 의 Time Series 타입 + TTL 을 검증하므로,
 * Spring Boot 시작 전에 호환 collection 이 존재하지 않으면 startup 이 fail-fast 한다.
 * Testcontainer 가 기동한 MongoDB 는 기본적으로 비어있으므로, IT 의 {@code static} 블록에서
 * 본 헬퍼를 호출하여 collection 을 사전 생성한다.</p>
 *
 * @since 2026-05
 */
public final class IotMongoTimeSeriesInitializer {

    private static final Logger log = LoggerFactory.getLogger(IotMongoTimeSeriesInitializer.class);

    private static final String COLLECTION = "iot_event_raw";
    private static final long TTL_SECONDS = 14L * 24 * 3600;
    private static final String TIME_FIELD = "observed_at";
    private static final String GRANULARITY = "seconds";
    private static final String DEFAULT_DB = "test";

    private IotMongoTimeSeriesInitializer() {
    }

    /**
     * 주어진 {@link MongoDBContainer} 의 {@code test} 데이터베이스에 {@code iot_event_raw}
     * Time Series collection 을 생성한다.
     *
     * <p>이미 존재하면 no-op 으로 종료한다. {@code timeField=observed_at},
     * {@code granularity=seconds}, {@code expireAfterSeconds=14d} 옵션으로 생성한다.</p>
     *
     * @param mongo 시작 완료된 Testcontainer MongoDB 인스턴스
     * @since 2026-05
     */
    public static void ensureCollection(final MongoDBContainer mongo) {
        try (MongoClient client = MongoClients.create(mongo.getReplicaSetUrl())) {
            final MongoDatabase db = client.getDatabase(DEFAULT_DB);
            final Document filter = new Document("name", COLLECTION);
            final Document result = db.runCommand(
                    new Document("listCollections", 1).append("filter", filter));
            final Document cursor = (Document) result.get("cursor");
            @SuppressWarnings("unchecked")
            final List<Document> firstBatch = (List<Document>) cursor.get("firstBatch");
            if (!firstBatch.isEmpty()) {
                return;
            }
            final Document timeseries = new Document("timeField", TIME_FIELD)
                    .append("granularity", GRANULARITY);
            db.runCommand(
                    new Document("create", COLLECTION)
                            .append("timeseries", timeseries)
                            .append("expireAfterSeconds", TTL_SECONDS));
            log.info("iot_event_raw Time Series collection 사전 생성 완료 (db={}, ttl={}s)",
                    DEFAULT_DB, TTL_SECONDS);
        }
    }
}
