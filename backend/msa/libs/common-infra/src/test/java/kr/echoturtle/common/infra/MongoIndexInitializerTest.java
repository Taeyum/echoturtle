package kr.echoturtle.common.infra;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MongoIndexInitializer} 단위 테스트.
 *
 * @since 2026-05-12
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MongoIndexInitializer 단위 테스트")
class MongoIndexInitializerTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CommonInfraMongoAutoConfiguration.class))
            .withUserConfiguration(MongoTestConfiguration.class)
            .withPropertyValues("echoturtle.common.infra.mongo.enabled=true");

    @Mock
    MongoTemplate mongoTemplate;

    @Mock
    IndexOperations indexOperations;

    @Test
    @DisplayName("@Document entity 의 선언형 index 를 createIndex 로 보장한다")
    void 선언형_index_createIndex_호출() throws Exception {
        // given
        final MongoMappingContext mappingContext = new MongoMappingContext();
        mappingContext.setInitialEntitySet(Set.of(TestDocument.class));
        mappingContext.afterPropertiesSet();

        when(this.mongoTemplate.indexOps(TestDocument.class)).thenReturn(this.indexOperations);
        when(this.indexOperations.createIndex(any(IndexDefinition.class))).thenReturn("uniq_raid_photo");

        final MongoIndexInitializer initializer = new MongoIndexInitializer(this.mongoTemplate, mappingContext);

        // when
        initializer.run(new DefaultApplicationArguments());

        // then
        verify(this.mongoTemplate).indexOps(TestDocument.class);
        verify(this.indexOperations, atLeastOnce()).createIndex(any(IndexDefinition.class));
    }

    @Test
    @DisplayName("Mongo opt-in 설정이 켜지면 index initializer bean 을 등록한다")
    void mongo_optIn_이면_initializer_등록() {
        this.contextRunner.run(context ->
                assertThat(context).hasSingleBean(MongoIndexInitializer.class));
    }

    @Configuration(proxyBeanMethods = false)
    static class MongoTestConfiguration {

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class);
        }

        @Bean
        MongoMappingContext mongoMappingContext() {
            return new MongoMappingContext();
        }
    }

    @Document(collection = "test_documents")
    @CompoundIndex(
            name = "uniq_raid_photo",
            def = "{ 'raidId': 1, 'photoId': 1 }",
            unique = true
    )
    static class TestDocument {

        @Id
        private String id;

        private String raidId;

        private String photoId;
    }
}
