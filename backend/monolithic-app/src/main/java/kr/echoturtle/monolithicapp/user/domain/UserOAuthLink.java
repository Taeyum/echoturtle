package kr.echoturtle.monolithicapp.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * OAuth provider 연결 정보 엔티티 — {@code user_oauth_link} 테이블에 매핑된다.
 *
 * <p>사용자 1명이 복수의 OAuth provider를 연결할 수 있다 (multiple provider per user).
 * (provider, external_id) 조합은 유일하다 ({@code user_oauth_provider_uk} 제약).</p>
 *
 * <p>설계 근거: V1__init_schema.sql {@code user_oauth_link} 테이블.</p>
 *
 * @since 2026-04-23
 */
@Entity
@Table(
        name = "user_oauth_link",
        uniqueConstraints = @UniqueConstraint(
                name = "user_oauth_provider_uk",
                columnNames = {"provider", "external_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserOAuthLink {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", columnDefinition = "uuid")
    private UUID id;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "user_id", nullable = false, columnDefinition = "uuid")
    private UUID userId;

    @Column(name = "provider", nullable = false, length = 16)
    private String provider;

    @Column(name = "external_id", nullable = false, length = 128)
    private String externalId;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "linked_at", nullable = false)
    private Instant linkedAt;

    /**
     * 내부 빌더 생성자.
     *
     * @param id         레코드 ID (UUIDv7)
     * @param userId     연결 대상 사용자 ID
     * @param provider   OAuth provider 식별자 (KAKAO/GOOGLE/NAVER)
     * @param externalId OAuth provider 측 사용자 ID
     * @param email      OAuth 이메일 (nullable)
     * @param linkedAt   연결 시각
     */
    @Builder(access = AccessLevel.PRIVATE)
    private UserOAuthLink(final UUID id, final UUID userId, final String provider,
                          final String externalId, final String email, final Instant linkedAt) {
        this.id = id;
        this.userId = userId;
        this.provider = provider;
        this.externalId = externalId;
        this.email = email;
        this.linkedAt = linkedAt;
    }

    /**
     * OAuth 연결 레코드를 생성하는 factory 메서드.
     *
     * @param id         애플리케이션에서 발급한 UUIDv7
     * @param userId     연결 대상 사용자 ID
     * @param provider   OAuth provider 식별자 (KAKAO/GOOGLE/NAVER)
     * @param externalId OAuth provider 측 사용자 ID
     * @param email      OAuth 이메일 (nullable)
     * @return 새 {@link UserOAuthLink} 인스턴스
     */
    public static UserOAuthLink of(final UUID id, final UUID userId, final String provider,
                                   final String externalId, final String email) {
        return UserOAuthLink.builder()
                .id(id)
                .userId(userId)
                .provider(provider)
                .externalId(externalId)
                .email(email)
                .linkedAt(Instant.now())
                .build();
    }
}
