package kr.echoturtle.monolithicapp.common.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import java.time.OffsetDateTime;
import lombok.Getter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 모든 도메인 Entity가 상속하는 공통 베이스 — 생성/수정 시각을 자동 관리한다.
 *
 * <p>DB 컬럼: <code>created_at TIMESTAMPTZ</code>, <code>updated_at TIMESTAMPTZ</code> (V1 schema).</p>
 * <p>UUIDv7 PK는 본 클래스에 두지 않으며, 각 Entity가 도메인별로 직접 정의한다 (userId/raidId 등).</p>
 * <p>활성 조건: {@code MonolithicAppApplication}에 {@code @EnableJpaAuditing} 선언 필수.</p>
 *
 * @since 2026-04-23
 */
@Getter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
