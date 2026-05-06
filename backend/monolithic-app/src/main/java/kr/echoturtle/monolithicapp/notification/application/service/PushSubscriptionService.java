package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionResult;
import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionUpsertCommand;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidPushSubscriptionException;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.EndpointHasher;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionJpaRepository;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

/**
 * 푸시 구독 등록 / 비활성화 서비스.
 *
 * <p>upsert 는 {@link PushSubscriptionRepository} 의 native SQL 을 통해 race-free 로 수행하며,
 * disable 은 {@link PushSubscriptionJpaRepository} 의 JPQL UPDATE 를 통해 멱등하게 처리한다.
 * endpoint / p256dh / auth 는 capability credential 이므로 로그에 원문을 노출하지 않는다.</p>
 *
 * @since 2026-05-07
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PushSubscriptionService {

    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final PushSubscriptionJpaRepository pushSubscriptionJpaRepository;
    private final UuidV7Generator uuidV7Generator;
    private final Clock systemClock;
    private final EndpointHasher endpointHasher;

    /**
     * 브라우저 PushSubscription 을 등록하거나 갱신한다.
     *
     * <p>endpoint 기준 upsert 이므로 같은 endpoint 가 존재하면 owner / keys / expires_at 을 갱신하고,
     * 미존재 시 새 row 를 생성한다.
     * expirationTime 이 null 이 아닌 경우 미래 시각이어야 하며, 그렇지 않으면 400 으로 응답한다.</p>
     *
     * @param command 구독 등록/갱신 command
     * @return 저장된 구독 ID 를 담은 result
     * @throws InvalidPushSubscriptionException endpoint 검증 실패 또는 expirationTime 이 과거인 경우
     * @since 2026-05-07
     */
    @Transactional
    public PushSubscriptionResult upsert(final PushSubscriptionUpsertCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        validateEndpoint(command.endpoint());
        final OffsetDateTime expiresAt = toExpiresAt(command.expirationTime(), now);
        final UUID newId = this.uuidV7Generator.next();

        final UUID savedId = this.pushSubscriptionRepository.upsertByEndpoint(
                newId,
                command.userId(),
                command.endpoint(),
                command.p256dh(),
                command.auth(),
                expiresAt,
                now
        );
        // endpoint 원문은 capability URL 이므로 SHA-256 해시만 기록한다.
        log.info("push.subscription.upsert userId={} subscriptionId={} endpointHash={}",
                command.userId(), savedId, this.endpointHasher.sha256(command.endpoint()));
        return PushSubscriptionResult.of(savedId);
    }

    /**
     * 현재 사용자 소유 구독을 소프트 삭제한다.
     *
     * <p>존재하지 않거나 타인 소유인 구독이어도 동일하게 성공 처리하여 ID 존재 여부를 노출하지 않는다.
     * 이미 비활성화된 구독에 대한 재호출도 멱등하게 성공으로 응답한다.</p>
     *
     * @param userId         인증된 사용자 ID
     * @param subscriptionId 비활성화 대상 구독 ID
     * @since 2026-05-07
     */
    @Transactional
    public void delete(final UUID userId, final UUID subscriptionId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(subscriptionId, "subscriptionId must not be null");

        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        // ownership 검증 포함 UPDATE. 미존재·타인 소유·이미 비활성은 0 반환 → 멱등 성공
        this.pushSubscriptionJpaRepository.markDisabled(subscriptionId, userId, now);
    }

    /**
     * endpoint 의 scheme 과 host 를 service 단계에서 검증한다.
     *
     * <p>DTO {@code @Pattern} 이 1차 차단하더라도 malformed URI / host blank 는 service 가 최종 책임.</p>
     *
     * @param endpoint 검증할 endpoint URL
     * @throws InvalidPushSubscriptionException 검증 실패 시
     */
    private static void validateEndpoint(final String endpoint) {
        final URI uri;
        try {
            uri = new URI(endpoint);
        } catch (final URISyntaxException ex) {
            throw new InvalidPushSubscriptionException("endpoint must be a valid URI");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new InvalidPushSubscriptionException("endpoint must use https scheme");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new InvalidPushSubscriptionException("endpoint host is required");
        }
    }

    /**
     * epoch millis 를 {@link OffsetDateTime} 으로 변환한다.
     *
     * <p>null 이면 null 을 반환한다. 값이 있으면 미래 시각이어야 하며, 과거이면 400 으로 reject 한다.</p>
     *
     * @param epochMillis FE 전달 epoch millis; null 허용
     * @param now         기준 시각
     * @return 변환된 만료 시각; null 허용
     * @throws InvalidPushSubscriptionException expirationTime 이 현재 이전인 경우
     */
    private static OffsetDateTime toExpiresAt(final Long epochMillis, final OffsetDateTime now) {
        if (epochMillis == null) {
            return null;
        }
        final OffsetDateTime expiresAt = Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC);
        if (!expiresAt.isAfter(now)) {
            throw new InvalidPushSubscriptionException("expirationTime must be in the future");
        }
        return expiresAt;
    }
}
