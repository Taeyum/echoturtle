package kr.echoturtle.monolithicapp.iot.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;

/**
 * IoT 이벤트 원본 도큐먼트가 사용하는 MongoDB 커스텀 변환기를 등록한다.
 *
 * <p>Spring Data MongoDB 의 기본 codec 은 {@link OffsetDateTime} 을 직접 직렬화하지 못한다.
 * 본 설정은 {@link OffsetDateTime} 과 {@link Date} 사이 양방향 변환기를 {@link MongoCustomConversions}
 * 빈으로 등록해 IoT raw 이벤트 도큐먼트의 시각 필드가 BSON 으로 정상 직렬화되도록 한다.
 * 모든 변환은 UTC 기준으로 정규화한다.</p>
 *
 * @since 2026-05
 */
@Configuration
public class MongoConversionConfig {

    /**
     * MongoDB 커스텀 변환기를 한 번에 등록한다.
     *
     * @return OffsetDateTime ↔ Date 양방향 변환기를 포함하는 {@link MongoCustomConversions}
     * @since 2026-05
     */
    @Bean
    public MongoCustomConversions mongoCustomConversions() {
        return new MongoCustomConversions(List.of(
                OffsetDateTimeToDateConverter.INSTANCE,
                DateToOffsetDateTimeConverter.INSTANCE
        ));
    }

    /**
     * BSON 직렬화 시 {@link OffsetDateTime} 을 UTC 기준 {@link Date} 로 변환한다.
     */
    @WritingConverter
    enum OffsetDateTimeToDateConverter implements Converter<OffsetDateTime, Date> {
        INSTANCE;

        @Override
        public Date convert(final OffsetDateTime source) {
            return Date.from(source.toInstant());
        }
    }

    /**
     * BSON 역직렬화 시 {@link Date} 를 UTC offset 의 {@link OffsetDateTime} 으로 복원한다.
     */
    @ReadingConverter
    enum DateToOffsetDateTimeConverter implements Converter<Date, OffsetDateTime> {
        INSTANCE;

        @Override
        public OffsetDateTime convert(final Date source) {
            return source.toInstant().atOffset(ZoneOffset.UTC);
        }
    }
}
