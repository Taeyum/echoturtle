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
 * 시작 시 {@code iot_event_raw} Time Series collection 의 존재/타입/TTL 을 보장 및 검증한다.
 *
 * <p>collection 이 존재하지 않으면 Time Series 옵션({@code timeField=observed_at},
 * {@code granularity=seconds}, {@code expireAfterSeconds=14d}) 으로 자동 생성한다.
 * 이미 존재하지만 일반 collection 으로 생성됐거나 TTL 불일치이면 fail-fast 하여
 * 잘못된 스키마로 운영 데이터가 쌓이는 것을 방지한다.</p>
 *
 * <p>자동 생성 도입 배경 (2026-05): 운영 트랩 — 모놀리식 prod 첫 부팅 시
 * {@code iot_event_raw} collection 이 없으면 {@link IllegalStateException} 으로 부팅 차단되던
 * 문제를 해소. idempotent 한 ensure-or-verify 패턴으로 운영 부담 감소.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IotMongoCollectionInitializer {

    private static final String COLLECTION = "iot_event_raw";
    private static final String TIME_FIELD = "observed_at";
    private static final String GRANULARITY = "seconds";
    private static final long EXPECTED_TTL_SEC = 14L * 24 * 3600;

    private final MongoTemplate mongoTemplate;

    /**
     * 애플리케이션 시작 시 {@code iot_event_raw} collection 을 보장(ensure)하고 검증(verify)한다.
     *
     * <p>collection 이 없으면 Time Series 옵션으로 자동 생성하고, 있으면 기존 옵션이
     * 기대값과 일치하는지 검증한다. idempotent.</p>
     *
     * @throws IllegalStateException collection 이 일반 collection 이거나, timeField/TTL 이 기대값과 불일치하는 경우
     * @since 2026-05
     */
    @EventListener(ApplicationStartedEvent.class)
    public void ensureCollection() {
        final MongoDatabase db = this.mongoTemplate.getDb();

        final Document collInfo = findCollectionInfo(db);
        if (collInfo == null) {
            log.info("iot.mongo.collection.ensure missing collection={} — Time Series collection 자동 생성", COLLECTION);
            createTimeSeriesCollection(db);
            verifyConfiguration(findCollectionInfo(db));
            return;
        }

        verifyConfiguration(collInfo);
    }

    /**
     * {@code iot_event_raw} collection 의 listCollections 결과를 반환한다.
     *
     * @param db MongoDB 데이터베이스 핸들
     * @return collection info Document, 없으면 {@code null}
     */
    private Document findCollectionInfo(final MongoDatabase db) {
        final Document filter = new Document("name", COLLECTION);
        final Document result = db.runCommand(
                new Document("listCollections", 1).append("filter", filter));

        final Document cursor = (Document) result.get("cursor");
        @SuppressWarnings("unchecked")
        final List<Document> firstBatch = (List<Document>) cursor.get("firstBatch");

        if (firstBatch.isEmpty()) {
            return null;
        }
        return firstBatch.get(0);
    }

    /**
     * {@code iot_event_raw} 를 Time Series collection 으로 생성한다.
     *
     * <p>옵션: {@code timeField=observed_at}, {@code granularity=seconds},
     * {@code expireAfterSeconds=14d}.</p>
     *
     * @param db MongoDB 데이터베이스 핸들
     */
    private void createTimeSeriesCollection(final MongoDatabase db) {
        final Document timeseries = new Document("timeField", TIME_FIELD)
                .append("granularity", GRANULARITY);
        db.runCommand(
                new Document("create", COLLECTION)
                        .append("timeseries", timeseries)
                        .append("expireAfterSeconds", EXPECTED_TTL_SEC));
        log.info("iot.mongo.collection.create ok name={} timeField={} granularity={} ttlSec={}",
                COLLECTION, TIME_FIELD, GRANULARITY, EXPECTED_TTL_SEC);
    }

    /**
     * 주어진 collection info 가 Time Series 옵션과 TTL 기대값을 만족하는지 검증한다.
     *
     * <p>fail-fast: 일반 collection / timeField 불일치 / TTL 불일치 시 즉시 예외.</p>
     *
     * @param collInfo listCollections 응답 Document (null 이면 IllegalStateException)
     * @throws IllegalStateException 검증 실패 시
     */
    private void verifyConfiguration(final Document collInfo) {
        if (collInfo == null) {
            throw new IllegalStateException(
                    "iot_event_raw collection 자동 생성 직후에도 listCollections 결과가 비었습니다. MongoDB 상태를 확인하세요.");
        }

        final Document options = (Document) collInfo.get("options");
        final Document timeseries = options == null ? null : (Document) options.get("timeseries");

        if (timeseries == null) {
            throw new IllegalStateException(
                    "iot_event_raw 가 Time Series collection 이 아닙니다. 수동으로 삭제 후 재생성해야 합니다.");
        }

        final String timeField = timeseries.getString("timeField");
        if (!TIME_FIELD.equals(timeField)) {
            throw new IllegalStateException(
                    "iot_event_raw timeField 불일치: actual=" + timeField + ", expected=" + TIME_FIELD);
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
