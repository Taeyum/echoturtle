package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 푸시 구독용 PostgreSQL native upsert SQL 캡슐화 repository.
 *
 * <p>application port 가 아닌 infrastructure custom repository.
 * native {@code INSERT ... ON CONFLICT (endpoint) DO UPDATE ... RETURNING id} 한 가지 책임만 담당하며,
 * 그 외의 조회 / 상태 전이는 {@link PushSubscriptionJpaRepository} 에 위임한다.</p>
 *
 * @since 2026-05-07
 */
public interface PushSubscriptionRepository {

    /**
     * endpoint 기준 native upsert 를 수행한다.
     *
     * <p>같은 endpoint 가 존재하면 owner / keys / expires_at / 활성 상태를 갱신하고,
     * 미존재 시 새 row 를 삽입한다.</p>
     *
     * @param id        신규 삽입 시 사용할 ID (conflict 시 기존 ID 반환)
     * @param userId    구독 소유 사용자 ID (conflict 시 owner 갱신)
     * @param endpoint  브라우저 Push service endpoint URL
     * @param p256dh    구독 공개 키 (base64url)
     * @param auth      구독 인증 시크릿 (base64url)
     * @param expiresAt 만료 시각; null 허용
     * @param now       upsert 기준 시각
     * @return 저장된 row 의 id (신규 삽입 또는 conflict update 결과)
     * @since 2026-05-07
     */
    UUID upsertByEndpoint(
            UUID id,
            UUID userId,
            String endpoint,
            String p256dh,
            String auth,
            OffsetDateTime expiresAt,
            OffsetDateTime now
    );
}
