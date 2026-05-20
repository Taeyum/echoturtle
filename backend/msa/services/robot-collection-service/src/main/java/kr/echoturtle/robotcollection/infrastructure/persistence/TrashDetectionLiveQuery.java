package kr.echoturtle.robotcollection.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import kr.echoturtle.robotcollection.api.dto.LiveTrashPhotoItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * 활성 레이드 실시간 쓰레기 검출 집계 native query bean.
 *
 * <p>{@code robot_collection.trash_detection} 에서 레이드 기준 클래스별 검출 건수 집계와
 * 이미지 목록 조회를 제공한다. {@code LOST} 상태 행은 집계·조회 양쪽에서 제외한다.</p>
 *
 * @since 2026-05-18
 */
@Repository
@RequiredArgsConstructor
public class TrashDetectionLiveQuery {

    private static final String AGGREGATE_BY_CLASS_SQL = """
            SELECT class_id, class_name, COUNT(*) AS cnt
            FROM robot_collection.trash_detection
            WHERE raid_id = :raidId
              AND detection_status <> 'LOST'
            GROUP BY class_id, class_name
            ORDER BY class_id
            """;

    private static final String PHOTOS_BY_CLASS_SQL = """
            SELECT id, class_id, class_name, image_url, observed_at
            FROM robot_collection.trash_detection
            WHERE raid_id = :raidId
              AND class_id = :classId
              AND detection_status <> 'LOST'
              AND image_url IS NOT NULL
            ORDER BY observed_at DESC
            LIMIT :size
            """;

    private final EntityManager entityManager;

    /**
     * 레이드에 속한 LOST 제외 쓰레기 검출 건수를 클래스별로 집계한다.
     *
     * <p>결과 배열 구조: {@code Object[]{classId(Number), className(String), count(Number)}}.</p>
     *
     * @param raidId 레이드 ID
     * @return 클래스별 집계 결과 목록 (결과 없으면 빈 리스트)
     * @since 2026-05-18
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> aggregateByClass(final UUID raidId) {
        return this.entityManager.createNativeQuery(AGGREGATE_BY_CLASS_SQL)
                .setParameter("raidId", raidId)
                .getResultList();
    }

    /**
     * 레이드의 특정 클래스 검출 이미지를 최신 순으로 조회한다.
     *
     * <p>LOST 상태 및 image_url 이 null 인 행은 제외한다.
     * {@code size} 건까지 반환하며 정렬 기준은 {@code observed_at DESC} 이다.</p>
     *
     * @param raidId  레이드 ID
     * @param classId 검출 클래스 번호
     * @param size    최대 반환 건수
     * @return 검출 이미지 항목 목록 (결과 없으면 빈 리스트)
     * @since 2026-05-18
     */
    @SuppressWarnings("unchecked")
    public List<LiveTrashPhotoItem> findPhotosByClass(final UUID raidId, final int classId, final int size) {
        final List<Object[]> rows = this.entityManager.createNativeQuery(PHOTOS_BY_CLASS_SQL)
                .setParameter("raidId", raidId)
                .setParameter("classId", classId)
                .setParameter("size", size)
                .getResultList();

        return rows.stream()
                .map(row -> new LiveTrashPhotoItem(
                        (UUID) row[0],
                        ((Number) row[1]).intValue(),
                        (String) row[2],
                        (String) row[3],
                        toOffsetDateTime(row[4])
                ))
                .toList();
    }

    /**
     * PG JDBC 가 {@code timestamptz} 컬럼을 드라이버 버전 / 설정에 따라
     * {@link OffsetDateTime} 또는 {@link Instant} 또는 {@link Timestamp} 로 반환할 수 있어
     * 모두 안전하게 {@link OffsetDateTime} 으로 변환한다.
     *
     * @param raw native query 결과 셀 객체
     * @return {@link OffsetDateTime} (입력이 null 이면 null)
     */
    private static OffsetDateTime toOffsetDateTime(final Object raw) {
        return switch (raw) {
            case null -> null;
            case OffsetDateTime odt -> odt;
            case Instant ins -> ins.atOffset(ZoneOffset.UTC);
            case Timestamp ts -> ts.toInstant().atOffset(ZoneOffset.UTC);
            default -> throw new IllegalStateException(
                    "unsupported observed_at type: " + raw.getClass());
        };
    }
}
