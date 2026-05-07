package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo;

import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * {@link IotMongoCollectionInitializer} 시작 가드 단위 테스트.
 *
 * <p>collection 미존재, 일반 collection, TTL 불일치, timeField 불일치 케이스에서 fail-fast 를 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("IotMongoCollectionInitializer 시작 가드")
class IotMongoCollectionInitializerTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private MongoDatabase mongoDatabase;

    @InjectMocks
    private IotMongoCollectionInitializer sut;

    private static final long VALID_TTL = 14L * 24 * 3600;

    /**
     * listCollections 응답 Document 를 조합하여 반환한다.
     */
    private Document buildListCollectionsResult(final List<Document> batch) {
        return new Document("cursor", new Document("firstBatch", batch));
    }

    private Document buildValidCollInfo() {
        final Document timeseries = new Document("timeField", "observed_at")
                .append("granularity", "seconds");
        final Document options = new Document("timeseries", timeseries)
                .append("expireAfterSeconds", VALID_TTL);
        return new Document("name", "iot_event_raw").append("options", options);
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("유효한 Time Series collection 이면 예외 없이 통과한다")
        void verify_validTimeSeries_noException() {
            // given
            when(mongoTemplate.getDb()).thenReturn(mongoDatabase);
            when(mongoDatabase.runCommand(any(Document.class)))
                    .thenReturn(buildListCollectionsResult(List.of(buildValidCollInfo())));

            // when / then
            assertDoesNotThrow(() -> sut.verify());
        }
    }

    @Nested
    @DisplayName("Negative Test — fail-fast 케이스")
    class NegativeTest {

        @Test
        @DisplayName("collection 이 존재하지 않으면 IllegalStateException 을 던진다")
        void verify_collectionNotFound_throwsIllegalStateException() {
            // given
            when(mongoTemplate.getDb()).thenReturn(mongoDatabase);
            when(mongoDatabase.runCommand(any(Document.class)))
                    .thenReturn(buildListCollectionsResult(List.of()));

            // when / then
            assertThatThrownBy(() -> sut.verify())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("iot_event_raw");
        }

        @Test
        @DisplayName("일반 collection 이면 IllegalStateException 을 던진다")
        void verify_notTimeSeries_throwsIllegalStateException() {
            // given
            final Document normalCollInfo = new Document("name", "iot_event_raw")
                    .append("options", new Document());
            when(mongoTemplate.getDb()).thenReturn(mongoDatabase);
            when(mongoDatabase.runCommand(any(Document.class)))
                    .thenReturn(buildListCollectionsResult(List.of(normalCollInfo)));

            // when / then
            assertThatThrownBy(() -> sut.verify())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Time Series");
        }

        @Test
        @DisplayName("TTL 이 불일치하면 IllegalStateException 을 던진다")
        void verify_ttlMismatch_throwsIllegalStateException() {
            // given
            final Document timeseries = new Document("timeField", "observed_at");
            final Document options = new Document("timeseries", timeseries)
                    .append("expireAfterSeconds", 7L * 24 * 3600); // 7일 — 불일치
            final Document collInfo = new Document("name", "iot_event_raw").append("options", options);
            when(mongoTemplate.getDb()).thenReturn(mongoDatabase);
            when(mongoDatabase.runCommand(any(Document.class)))
                    .thenReturn(buildListCollectionsResult(List.of(collInfo)));

            // when / then
            assertThatThrownBy(() -> sut.verify())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("TTL");
        }

        @Test
        @DisplayName("timeField 가 observed_at 이 아니면 IllegalStateException 을 던진다")
        void verify_wrongTimeField_throwsIllegalStateException() {
            // given
            final Document timeseries = new Document("timeField", "created_at"); // 잘못된 timeField
            final Document options = new Document("timeseries", timeseries)
                    .append("expireAfterSeconds", VALID_TTL);
            final Document collInfo = new Document("name", "iot_event_raw").append("options", options);
            when(mongoTemplate.getDb()).thenReturn(mongoDatabase);
            when(mongoDatabase.runCommand(any(Document.class)))
                    .thenReturn(buildListCollectionsResult(List.of(collInfo)));

            // when / then
            assertThatThrownBy(() -> sut.verify())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("timeField");
        }

        @Test
        @DisplayName("options 가 null 이면 IllegalStateException 을 던진다")
        void verify_nullOptions_throwsIllegalStateException() {
            // given
            final Document collInfo = new Document("name", "iot_event_raw");
            // options 없음 — null 반환
            when(mongoTemplate.getDb()).thenReturn(mongoDatabase);
            when(mongoDatabase.runCommand(any(Document.class)))
                    .thenReturn(buildListCollectionsResult(List.of(collInfo)));

            // when / then
            assertThatThrownBy(() -> sut.verify())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Time Series");
        }
    }
}
