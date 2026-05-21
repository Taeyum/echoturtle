package kr.echoturtle.common.infra;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.IndexResolver;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.mapping.MongoPersistentEntity;

/**
 * {@link Document} entity 의 선언형 Mongo index 를 기동 시 보장한다.
 *
 * <p>Spring Boot 는 운영 안전성 때문에 {@code auto-index-creation=false} 가 기본값이다.
 * 서비스 정책이 unique index 에 의존하는 경우 annotation 선언만으로는 충분하지 않으므로,
 * common-infra opt-in Mongo 설정에서 명시적으로 {@code createIndex} 를 수행한다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@RequiredArgsConstructor
@ConditionalOnBean({MongoTemplate.class, MongoMappingContext.class})
@ConditionalOnProperty(
        prefix = "echoturtle.common.infra.mongo",
        name = "ensure-index",
        havingValue = "true",
        matchIfMissing = true
)
public class MongoIndexInitializer implements ApplicationRunner {

    private final MongoTemplate mongoTemplate;
    private final MongoMappingContext mappingContext;

    @Override
    public void run(final ApplicationArguments args) {
        final IndexResolver resolver = new MongoPersistentEntityIndexResolver(this.mappingContext);
        this.mappingContext.getPersistentEntities().stream()
                .filter(entity -> entity.getType().isAnnotationPresent(Document.class))
                .forEach(entity -> this.ensureIndexes(resolver, entity));
    }

    private void ensureIndexes(
            final IndexResolver resolver,
            final MongoPersistentEntity<?> entity) {
        final IndexOperations indexOperations = this.mongoTemplate.indexOps(entity.getType());
        resolver.resolveIndexFor(entity.getType())
                .forEach(index -> this.ensureIndex(indexOperations, entity, index));
    }

    private void ensureIndex(
            final IndexOperations indexOperations,
            final MongoPersistentEntity<?> entity,
            final IndexDefinition index) {
        try {
            final String indexName = indexOperations.createIndex(index);
            log.info("Mongo index 보장 완료 — entity={}, index={}", entity.getType().getSimpleName(), indexName);
        } catch (final RuntimeException e) {
            log.error("Mongo index 보장 실패 — entity={}, index={}", entity.getType().getSimpleName(), index, e);
            throw e;
        }
    }
}
