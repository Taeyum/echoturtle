package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo;

import com.mongodb.client.MongoDatabase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 시작 시 {@code iot_event_raw} Time Series collection 의 존재/타입/TTL 을 검증한다.
 *
 * <p>일반 collection 으로 생성됐거나 TTL 불일치이면 fail-fast 하여 잘못된 스키마로
 * 운영 데이터가 쌓이는 것을 방지한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IotMongoCollectionInitializer {

    private static final String COLLECTION = "iot_event_raw";
    private static final long EXPECTED_TTL_SEC = 14L * 24 * 3600;

    private final MongoTemplate mongoTemplate;

    /**
     * 애플리케이션 시작 시 {@code iot_event_raw} collection 의 유효성을 검증한다.
     *
     * @throws IllegalStateException collection 이 존재하지 않거나, Time Series 가 아니거나, TTL 이 불일치하는 경우
     * @since 2026-05
     */
    @EventListener(ApplicationStartedEvent.class)
    public void verify() {
        final MongoDatabase db = this.mongoTemplate.getDb();
        final Document filter = new Document("name", COLLECTION);
        final Document result = db.runCommand(
                new Document("listCollections", 1).append("filter", filter));

        final Document cursor = (Document) result.get("cursor");
        @SuppressWarnings("unchecked")
        final List<Document> firstBatch = (List<Document>) cursor.get("firstBatch");

        if (firstBatch.isEmpty()) {
            throw new IllegalStateException(
                    "iot_event_raw collection 이 존재하지 않습니다. MongoDB 초기화를 확인하세요.");
        }

        final Document collInfo = firstBatch.get(0);
        final Document options = (Document) collInfo.get("options");
        final Document timeseries = options == null ? null : (Document) options.get("timeseries");

        if (timeseries == null) {
            throw new IllegalStateException(
                    "iot_event_raw 가 Time Series collection 이 아닙니다. 수동으로 삭제 후 재생성해야 합니다.");
        }

        final String timeField = timeseries.getString("timeField");
        if (!"observed_at".equals(timeField)) {
            throw new IllegalStateException(
                    "iot_event_raw timeField 불일치: actual=" + timeField + ", expected=observed_at");
        }

        final Long ttl = options.getLong("expireAfterSeconds");
        if (ttl == null || ttl != EXPECTED_TTL_SEC) {
            throw new IllegalStateException(
                    "iot_event_raw TTL 불일치: actual=" + ttl + ", expected=" + EXPECTED_TTL_SEC);
        }

        log.info("iot.mongo.collection.verify ok name={} timeField={} ttlSec={}",
                COLLECTION, timeField, ttl);
    }
}
