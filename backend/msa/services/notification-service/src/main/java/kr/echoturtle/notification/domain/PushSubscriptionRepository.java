package kr.echoturtle.notification.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Push 구독 영속화 port 인터페이스.
 *
 * <p>domain 계층이 정의하는 port 로, infrastructure 계층의 구현체에 대한 의존성을 역전한다.
 * native upsert / JPQL 기반 조회·상태 전이를 모두 포함하는 단일 port 다.</p>
 *
 * @since 2026-05-17
 */
public interface PushSubscriptionRepository {

    /**
     * endpoint 기준 native upsert 를 수행한다.
     *
     * <p>같은 endpoint 가 존재하면 keys / expires_at / 활성 상태를 갱신하고,
     * 미존재 시 새 row 를 삽입한다. race-free 보장 (UNIQUE endpoint + ON CONFLICT).</p>
     *
     * @param id        신규 삽입 시 사용할 ID (conflict 시 기존 ID 반환)
     * @param userId    구독 소유 사용자 ID
     * @param endpoint  브라우저 Push service endpoint URL
     * @param p256dh    구독 공개 키 (base64url)
     * @param auth      구독 인증 시크릿 (base64url)
     * @param expiresAt 만료 시각; null 허용
     * @param now       upsert 기준 시각
     * @return {@link UpsertOutcome.Inserted} 또는 {@link UpsertOutcome.Updated}
     * @since 2026-05-17
     */
    UpsertOutcome upsertByEndpoint(
            UUID id,
            UUID userId,
            String endpoint,
            String p256dh,
            String auth,
            OffsetDateTime expiresAt,
            OffsetDateTime now
    );

    /**
     * 구독 ID 로 구독을 조회한다 (활성/비활성 포함).
     *
     * @param id 조회할 구독 UUID
     * @return 구독; 미존재 시 empty
     * @since 2026-05-17
     */
    Optional<PushSubscription> findById(UUID id);

    /**
     * endpoint 로 활성 구독을 조회한다.
     *
     * @param endpoint 조회할 endpoint URL
     * @return 활성 구독; 미존재 또는 비활성 시 empty
     * @since 2026-05-17
     */
    Optional<PushSubscription> findActiveByEndpoint(String endpoint);

    /**
     * 사용자의 활성 구독 목록을 조회한다.
     *
     * @param userId 사용자 ID
     * @return 활성 구독 목록; 없으면 빈 리스트
     * @since 2026-05-17
     */
    List<PushSubscription> findActiveByUserId(UUID userId);

    /**
     * 사용자의 모든 활성 구독을 일괄 소프트 삭제한다.
     *
     * <p>이미 비활성화된 구독은 변경하지 않는다 (멱등).</p>
     *
     * @param userId 소유 사용자 ID
     * @param now    비활성화 기준 시각
     * @return 변경된 row 수
     * @since 2026-05-17
     */
    int disableAllActiveByUserId(UUID userId, OffsetDateTime now);
}
