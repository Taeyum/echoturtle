package kr.echoturtle.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 사용자 소셜 OAuth 연결 Entity.
 *
 * <p>User Aggregate의 연관 Entity다. User와의 관계는 user_id UUID 참조로만 연결한다.
 * JPA @ManyToOne 연관은 설정하지 않아 cross-Aggregate fetch 방지.</p>
 *
 * <p>불변식: (provider, provider_sub) 조합은 전역에서 unique하다.
 * 한 provider에 동일한 sub가 두 개의 사용자에 연결될 수 없다.</p>
 *
 * @since 2026-05-10
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "user_oauth_links", schema = "user_core")
public class UserOAuthLink {

    /** UUIDv7 — 애플리케이션 발급. */
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    /** 연결 대상 사용자 ID (users.id FK — opaque UUID 참조). */
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** OAuth 제공자 (GOOGLE | KAKAO | NAVER). */
    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 32, updatable = false)
    private OAuthProvider provider;

    /** 제공자 sub claim (OAuth 고유 식별자). */
    @Column(name = "provider_sub", nullable = false, length = 128, updatable = false)
    private String providerSub;

    /** OAuth 연결 완료 시각. */
    @Column(name = "linked_at", nullable = false, updatable = false)
    private OffsetDateTime linkedAt;

    /**
     * 신규 OAuth 연결을 생성한다.
     *
     * @param id          UUIDv7 식별자
     * @param userId      연결 대상 사용자 ID
     * @param provider    OAuth 제공자
     * @param providerSub 제공자 sub claim
     * @return 새 {@link UserOAuthLink} 인스턴스
     */
    public static UserOAuthLink create(
            UUID id,
            UUID userId,
            OAuthProvider provider,
            String providerSub) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(provider, "provider must not be null");
        Objects.requireNonNull(providerSub, "providerSub must not be null");

        UserOAuthLink link = new UserOAuthLink();
        link.id = id;
        link.userId = userId;
        link.provider = provider;
        link.providerSub = providerSub.strip();
        link.linkedAt = OffsetDateTime.now();
        return link;
    }
}
