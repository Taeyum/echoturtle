package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.mongo;

import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link IotMongoCollectionInitializer} 시작 가드 단위 테스트.
 *
 * <p>ensure-or-verify 패턴 (2026-05 운영 트랩 회피):
 * <ul>
 *   <li>collection 없으면 Time Series 옵션으로 자동 생성</li>
 *   <li>이미 있으면 옵션 검증만 수행 (timeseries/timeField/TTL)</li>
 * </ul>
 * </p>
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

    private static final String COLLECTION = "iot_event_raw";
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
        return new Document("name", COLLECTION).append("options", options);
    }

    /**
     * runCommand 동작을 stub 한다.
     * <p>{@code listCollections} 는 {@code collInfoRef} 의 현재 값을 반환하고,
     * {@code create} 명령은 {@code collInfoRef} 를 유효한 Time Series collection 으로 갱신한다.
     * 그 외 명령은 빈 Document 를 반환한다.</p>
     */
    private void stubRunCommand(final AtomicReference<Document> collInfoRef) {
        when(mongoTemplate.getDb()).thenReturn(mongoDatabase);
        when(mongoDatabase.runCommand(any(Document.class))).thenAnswer(invocation -> {
            final Document cmd = invocation.getArgument(0);
            if (cmd.containsKey("listCollections")) {
                final Document current = collInfoRef.get();
                return buildListCollectionsResult(current == null ? List.of() : List.of(current));
            }
            if (cmd.containsKey("create")) {
                // 자동 생성 시뮬레이션: 유효한 Time Series collection 으로 등록
                collInfoRef.set(buildValidCollInfo());
                return new Document("ok", 1.0);
            }
            return new Document("ok", 1.0);
        });
    }

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("유효한 Time Series collection 이 이미 있으면 예외 없이 통과한다")
        void ensureCollection_validTimeSeries_noException() {
            // given
            final AtomicReference<Document> ref = new AtomicReference<>(buildValidCollInfo());
            stubRunCommand(ref);

            // when / then
            assertDoesNotThrow(() -> sut.ensureCollection());

            // then — create 명령은 호출되지 않음 (이미 존재)
            verify(mongoDatabase, never()).runCommand(commandMatching("create", COLLECTION));
        }

        @Test
        @DisplayName("collection 이 없으면 Time Series 옵션으로 자동 생성하고 통과한다")
        void ensureCollection_missing_autoCreatesAndPasses() {
            // given — collection 미존재 상태로 시작
            final AtomicReference<Document> ref = new AtomicReference<>(null);
            stubRunCommand(ref);

            // when / then — 예외 없이 통과
            assertDoesNotThrow(() -> sut.ensureCollection());

            // then — create 명령이 정확한 옵션으로 호출되었는지 검증
            final ArgumentCaptor<Document> captor = ArgumentCaptor.forClass(Document.class);
            verify(mongoDatabase, times(3)).runCommand(captor.capture());

            // 호출 순서: 1) listCollections (missing), 2) create, 3) listCollections (verify)
            final Document createCmd = captor.getAllValues().stream()
                    .filter(d -> d.containsKey("create"))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("create 명령이 호출되지 않았다"));

            assertThat(createCmd.getString("create")).isEqualTo(COLLECTION);
            assertThat(createCmd.getLong("expireAfterSeconds")).isEqualTo(VALID_TTL);
            final Document ts = (Document) createCmd.get("timeseries");
            assertThat(ts.getString("timeField")).isEqualTo("observed_at");
            assertThat(ts.getString("granularity")).isEqualTo("seconds");
        }
    }

    @Nested
    @DisplayName("Negative Test — fail-fast 케이스 (이미 존재하나 옵션 불일치)")
    class NegativeTest {

        @Test
        @DisplayName("일반 collection 이 이미 존재하면 IllegalStateException 을 던진다")
        void ensureCollection_existsAsNormalCollection_throws() {
            // given — timeseries 옵션 없는 일반 collection
            final Document normalCollInfo = new Document("name", COLLECTION)
                    .append("options", new Document());
            final AtomicReference<Document> ref = new AtomicReference<>(normalCollInfo);
            stubRunCommand(ref);

            // when / then
            assertThatThrownBy(() -> sut.ensureCollection())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Time Series");

            // then — create 명령은 호출되지 않음 (이미 존재하므로)
            verify(mongoDatabase, never()).runCommand(commandMatching("create", COLLECTION));
        }

        @Test
        @DisplayName("options 가 null 이면 IllegalStateException 을 던진다")
        void ensureCollection_nullOptions_throws() {
            // given — options 자체가 없는 collection
            final Document collInfo = new Document("name", COLLECTION);
            final AtomicReference<Document> ref = new AtomicReference<>(collInfo);
            stubRunCommand(ref);

            // when / then
            assertThatThrownBy(() -> sut.ensureCollection())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Time Series");
        }

        @Test
        @DisplayName("TTL 이 불일치하면 IllegalStateException 을 던진다")
        void ensureCollection_ttlMismatch_throws() {
            // given — 7일 TTL 로 잘못 만들어진 Time Series collection
            final Document timeseries = new Document("timeField", "observed_at");
            final Document options = new Document("timeseries", timeseries)
                    .append("expireAfterSeconds", 7L * 24 * 3600);
            final Document collInfo = new Document("name", COLLECTION).append("options", options);
            final AtomicReference<Document> ref = new AtomicReference<>(collInfo);
            stubRunCommand(ref);

            // when / then
            assertThatThrownBy(() -> sut.ensureCollection())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("TTL");
        }

        @Test
        @DisplayName("timeField 가 observed_at 이 아니면 IllegalStateException 을 던진다")
        void ensureCollection_wrongTimeField_throws() {
            // given
            final Document timeseries = new Document("timeField", "created_at");
            final Document options = new Document("timeseries", timeseries)
                    .append("expireAfterSeconds", VALID_TTL);
            final Document collInfo = new Document("name", COLLECTION).append("options", options);
            final AtomicReference<Document> ref = new AtomicReference<>(collInfo);
            stubRunCommand(ref);

            // when / then
            assertThatThrownBy(() -> sut.ensureCollection())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("timeField");
        }
    }

    /**
     * 주어진 command key 와 value 를 갖는 Document 와 매칭되는 ArgumentMatcher.
     */
    private static Document commandMatching(final String key, final String value) {
        return org.mockito.ArgumentMatchers.argThat(doc ->
                doc != null && value.equals(doc.getString(key))
        );
    }
}
