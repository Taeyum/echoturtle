package kr.echoturtle.common.domain;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link BaseEntity} 및 {@link UuidV7Generator} 단위 테스트.
 *
 * <p>BaseEntity는 JPA Auditing 인프라 없이 필드 접근만 검증하며,
 * UuidV7Generator는 버전 식별자·단조증가·고유성을 검증한다.</p>
 *
 * @since 2026-05-10
 */
@DisplayName("공통 도메인 단위 테스트")
class BaseEntityTest {

    /**
     * 테스트용 구체 엔티티 — BaseEntity 인스턴스화를 위한 최소 구현체.
     */
    static class StubEntity extends BaseEntity {
        // 추상 클래스 인스턴스화용 최소 구현체
    }

    // =========================================================
    // BaseEntity 테스트 (40 Happy : 30 Edge : 30 Negative)
    // =========================================================

    @Nested
    @DisplayName("BaseEntity — 필드 접근")
    class BaseEntityFieldTest {

        @Nested
        @DisplayName("Happy Path")
        class HappyPath {

            @Test
            @DisplayName("createdAt 필드를 직접 주입하면 getCreatedAt()으로 조회된다")
            void getCreatedAt_returnsInjectedValue() {
                // Given
                StubEntity entity = new StubEntity();
                OffsetDateTime now = OffsetDateTime.now();
                ReflectionTestUtils.setField(entity, "createdAt", now);

                // When
                OffsetDateTime result = entity.getCreatedAt();

                // Then
                assertThat(result).isEqualTo(now);
            }

            @Test
            @DisplayName("updatedAt 필드를 직접 주입하면 getUpdatedAt()으로 조회된다")
            void getUpdatedAt_returnsInjectedValue() {
                // Given
                StubEntity entity = new StubEntity();
                OffsetDateTime now = OffsetDateTime.now();
                ReflectionTestUtils.setField(entity, "updatedAt", now);

                // When
                OffsetDateTime result = entity.getUpdatedAt();

                // Then
                assertThat(result).isEqualTo(now);
            }

            @Test
            @DisplayName("createdAt 은 updatedAt 보다 이전이거나 같은 시각을 허용한다")
            void createdAt_isBeforeOrEqualToUpdatedAt() {
                // Given
                StubEntity entity = new StubEntity();
                OffsetDateTime created = OffsetDateTime.parse("2026-01-01T00:00:00+09:00");
                OffsetDateTime updated = OffsetDateTime.parse("2026-06-01T12:00:00+09:00");
                ReflectionTestUtils.setField(entity, "createdAt", created);
                ReflectionTestUtils.setField(entity, "updatedAt", updated);

                // When / Then
                assertThat(entity.getCreatedAt()).isBefore(entity.getUpdatedAt());
            }
        }

        @Nested
        @DisplayName("Edge Case")
        class EdgeCase {

            @Test
            @DisplayName("createdAt 과 updatedAt 이 동일 시각이면 두 값이 같다")
            void createdAt_equalsUpdatedAt_whenSameInstant() {
                // Given
                StubEntity entity = new StubEntity();
                OffsetDateTime sameInstant = OffsetDateTime.parse("2026-04-23T10:00:00Z");
                ReflectionTestUtils.setField(entity, "createdAt", sameInstant);
                ReflectionTestUtils.setField(entity, "updatedAt", sameInstant);

                // When / Then
                assertThat(entity.getCreatedAt()).isEqualTo(entity.getUpdatedAt());
            }

            @Test
            @DisplayName("오프셋이 다른 동일 순간의 OffsetDateTime을 createdAt에 주입하면 Instant 기준 동치를 인식한다")
            void createdAt_sameInstantDifferentOffset_isEqualByInstant() {
                // Given
                StubEntity entity = new StubEntity();
                OffsetDateTime utc = OffsetDateTime.parse("2026-04-23T01:00:00Z");
                OffsetDateTime kst = OffsetDateTime.parse("2026-04-23T10:00:00+09:00");
                ReflectionTestUtils.setField(entity, "createdAt", utc);

                // When / Then
                // toInstant() 비교: 동일 순간인지만 검증 (오프셋 무관)
                assertThat(entity.getCreatedAt().toInstant()).isEqualTo(kst.toInstant());
            }

            @Test
            @DisplayName("BaseEntity 는 추상 클래스이므로 직접 인스턴스화가 불가능하다")
            void baseEntity_isAbstract() {
                // When / Then
                assertThat(java.lang.reflect.Modifier.isAbstract(BaseEntity.class.getModifiers()))
                        .isTrue();
            }
        }

        @Nested
        @DisplayName("Negative Test")
        class NegativeTest {

            @Test
            @DisplayName("주입 전에는 createdAt이 null이다")
            void createdAt_isNull_beforeAuditingFires() {
                // Given
                StubEntity entity = new StubEntity();

                // When / Then
                assertThat(entity.getCreatedAt()).isNull();
            }

            @Test
            @DisplayName("주입 전에는 updatedAt이 null이다")
            void updatedAt_isNull_beforeAuditingFires() {
                // Given
                StubEntity entity = new StubEntity();

                // When / Then
                assertThat(entity.getUpdatedAt()).isNull();
            }

            @Test
            @DisplayName("updatedAt 이 createdAt 보다 이전 값으로 주입되더라도 getter는 그대로 반환한다 (제약은 DB/Auditing 계층 담당)")
            void updatedAt_beforeCreatedAt_getterReturnsAsIs() {
                // Given
                StubEntity entity = new StubEntity();
                OffsetDateTime created = OffsetDateTime.parse("2026-06-01T12:00:00Z");
                OffsetDateTime updated = OffsetDateTime.parse("2026-01-01T00:00:00Z");
                ReflectionTestUtils.setField(entity, "createdAt", created);
                ReflectionTestUtils.setField(entity, "updatedAt", updated);

                // When / Then
                assertThat(entity.getUpdatedAt()).isBefore(entity.getCreatedAt());
            }
        }
    }

    // =========================================================
    // UuidV7Generator 테스트 (40 Happy : 30 Edge : 30 Negative)
    // =========================================================

    @Nested
    @DisplayName("UuidV7Generator — UUID 발급")
    class UuidV7GeneratorTest {

        @Nested
        @DisplayName("Happy Path")
        class HappyPath {

            @Test
            @DisplayName("next()는 null이 아닌 UUID를 반환한다")
            void next_returnsNonNullUuid() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();

                // When
                UUID result = generator.next();

                // Then
                assertThat(result).isNotNull();
            }

            @Test
            @DisplayName("next()가 반환하는 UUID 버전은 7이다")
            void next_returnsVersion7Uuid() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();

                // When
                UUID result = generator.next();

                // Then
                assertThat(result.version()).isEqualTo(7);
            }

            @Test
            @DisplayName("연속 호출된 두 UUID는 서로 다른 값이다")
            void next_consecutiveCalls_returnDistinctValues() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();

                // When
                UUID first = generator.next();
                UUID second = generator.next();

                // Then
                assertThat(first).isNotEqualTo(second);
            }
        }

        @Nested
        @DisplayName("Edge Case")
        class EdgeCase {

            @Test
            @DisplayName("UUIDv7 다수 발급 시 문자열 사전 순서가 시간 순서와 일치한다")
            void next_multipleUuids_areLexicographicallyOrdered() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();
                int count = 20;
                List<UUID> uuids = new ArrayList<>(count);

                // When
                for (int i = 0; i < count; i++) {
                    uuids.add(generator.next());
                }

                // Then — 사전순 정렬 후 원본과 동일하면 단조증가
                List<UUID> sorted = uuids.stream()
                        .sorted()
                        .toList();
                assertThat(uuids).isEqualTo(sorted);
            }

            @Test
            @DisplayName("UUIDv7 다수 발급 시 모두 고유한 값이다")
            void next_multipleUuids_areAllUnique() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();
                int count = 100;

                // When
                List<UUID> uuids = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    uuids.add(generator.next());
                }

                // Then
                assertThat(uuids).doesNotHaveDuplicates();
            }

            @Test
            @DisplayName("next()가 반환하는 UUID 변형(variant)은 IETF(2)이다")
            void next_returnsIetfVariantUuid() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();

                // When
                UUID result = generator.next();

                // Then — variant 2 = RFC 4122 (IETF)
                assertThat(result.variant()).isEqualTo(2);
            }
        }

        @Nested
        @DisplayName("Negative Test")
        class NegativeTest {

            @Test
            @DisplayName("UUIDv7은 UUIDv4(random)와 버전이 다르다")
            void next_isNotVersion4() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();

                // When
                UUID result = generator.next();

                // Then
                assertThat(result.version()).isNotEqualTo(4);
            }

            @Test
            @DisplayName("UUIDv7은 NIL UUID(전체 0)와 같지 않다")
            void next_isNotNilUuid() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();
                UUID nil = new UUID(0L, 0L);

                // When
                UUID result = generator.next();

                // Then
                assertThat(result).isNotEqualTo(nil);
            }

            @Test
            @DisplayName("UUIDv7은 MAX UUID(전체 f)와 같지 않다")
            void next_isNotMaxUuid() {
                // Given
                UuidV7Generator generator = new UuidV7Generator();
                UUID max = new UUID(0xFFFFFFFFFFFFFFFFL, 0xFFFFFFFFFFFFFFFFL);

                // When
                UUID result = generator.next();

                // Then
                assertThat(result).isNotEqualTo(max);
            }
        }
    }
}
