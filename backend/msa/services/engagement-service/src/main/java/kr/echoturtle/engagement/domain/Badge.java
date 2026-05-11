package kr.echoturtle.engagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 뱃지 마스터 데이터 엔티티.
 *
 * <p>{@code engagement.badges} 테이블에 매핑된다.</p>
 * <p>{@code code}는 UNIQUE 제약 — 정책 변경 시에도 코드로 식별한다.</p>
 *
 * @since 2026-05-11
 */
@Entity
@Table(name = "badges", schema = "engagement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Badge {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(columnDefinition = "uuid")
    private UUID id;

    @Column(nullable = false, length = 40, unique = true)
    private String code;

    @Column(nullable = false, length = 80)
    private String title;

    @Column(length = 200)
    private String description;

    @Column(name = "icon_url", length = 255)
    private String iconUrl;

    @Column(name = "point_threshold")
    private Integer pointThreshold;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /**
     * 뱃지 생성 빌더 생성자.
     *
     * @param id             UUIDv7 PK
     * @param code           뱃지 코드 (UNIQUE)
     * @param title          뱃지 이름
     * @param description    뱃지 설명
     * @param iconUrl        아이콘 URL
     * @param pointThreshold 획득 기준 포인트
     * @since 2026-05-11
     */
    @Builder
    private Badge(
            final UUID id,
            final String code,
            final String title,
            final String description,
            final String iconUrl,
            final Integer pointThreshold) {
        this.id = id;
        this.code = code;
        this.title = title;
        this.description = description;
        this.iconUrl = iconUrl;
        this.pointThreshold = pointThreshold;
        this.createdAt = OffsetDateTime.now();
    }
}
