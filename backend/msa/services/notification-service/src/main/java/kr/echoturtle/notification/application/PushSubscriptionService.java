package kr.echoturtle.notification.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.notification.common.InvalidPushSubscriptionException;
import kr.echoturtle.notification.common.NotificationErrorCode;
import kr.echoturtle.notification.domain.PushSubscriptionRepository;
import kr.echoturtle.notification.domain.UpsertOutcome;
import kr.echoturtle.notification.infrastructure.util.EndpointHasher;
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
 * Push 구독 upsert / 삭제 비즈니스 로직을 수행한다.
 *
 * <p>endpoint URI 파싱, scheme·host 검증, expirationTime 미래 여부 등
 * HTTP 레이어 Bean Validation 이후의 도메인 의미론 검증을 담당한다.
 * 모든 검증에 Fail Fast 원칙을 적용하여 잘못된 입력을 즉시 거부한다.</p>
 *
 * <p>트랜잭션 정책: 클래스 레벨 {@code readOnly=true}, 쓰기 메서드에 {@code @Transactional} 별도 선언.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PushSubscriptionService {

    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final UuidV7Generator uuidV7Generator;
    private final Clock clock;

    /**
     * Push 구독을 upsert 한다.
     *
     * <p>endpoint 기준으로 동일 구독이 존재하면 키쌍·만료 시각을 갱신하고,
     * 없으면 신규 삽입한다. 비활성화된 구독도 재활성화된다.</p>
     *
     * <p>2차 도메인 검증:
     * <ol>
     *   <li>endpoint URI 파싱 가능 여부</li>
     *   <li>scheme 이 {@code https} 인지</li>
     *   <li>host 가 비어있지 않은지</li>
     *   <li>expirationTime 이 null 이거나 현재보다 미래인지</li>
     * </ol>
     * </p>
     *
     * @param command upsert 커맨드 (userId, endpoint, expirationTime, p256dh, auth)
     * @return 저장된 구독 ID 와 UpsertOutcome 을 담은 결과
     * @throws InvalidPushSubscriptionException endpoint 또는 expirationTime 검증 실패 시
     * @since 2026-05-17
     */
    @Transactional
    public PushSubscriptionResult upsert(final PushSubscriptionUpsertCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        validateEndpoint(command.endpoint());
        final OffsetDateTime expiresAt = resolveExpiresAt(command.expirationTime());

        final UUID newId = this.uuidV7Generator.next();
        final OffsetDateTime now = OffsetDateTime.now(this.clock.withZone(ZoneOffset.UTC));

        final UpsertOutcome outcome = this.pushSubscriptionRepository.upsertByEndpoint(
                newId,
                command.userId(),
                command.endpoint(),
                command.p256dh(),
                command.auth(),
                expiresAt,
                now
        );

        log.info("Push 구독 upsert 완료: userId={}, endpointHash={}, outcome={}",
                command.userId(),
                EndpointHasher.shortHash(command.endpoint()),
                outcome.getClass().getSimpleName());

        return new PushSubscriptionResult(outcome.id(), outcome);
    }

    /**
     * Push 구독을 소프트 삭제한다.
     *
     * <p>4가지 경우 모두 멱등하게 204 를 반환하기 위해 서비스 레이어에서 예외를 던지지 않는다:
     * <ul>
     *   <li>본인 활성 구독 — 소프트 삭제 수행</li>
     *   <li>타인 구독 — 무시 (403 노출 방지로 멱등 처리)</li>
     *   <li>이미 비활성 구독 — 무시</li>
     *   <li>미존재 구독 — 무시</li>
     * </ul>
     * </p>
     *
     * @param subscriptionId 삭제 대상 구독 UUID
     * @param requestUserId  요청 사용자 UUID (principal 에서 추출)
     * @since 2026-05-17
     */
    @Transactional
    public void delete(final UUID subscriptionId, final UUID requestUserId) {
        Objects.requireNonNull(subscriptionId, "subscriptionId must not be null");
        Objects.requireNonNull(requestUserId, "requestUserId must not be null");

        final OffsetDateTime now = OffsetDateTime.now(this.clock.withZone(ZoneOffset.UTC));

        this.pushSubscriptionRepository.findById(subscriptionId)
                .filter(sub -> sub.isOwnedBy(requestUserId))
                .filter(sub -> sub.isActive())
                .ifPresent(sub -> {
                    sub.disable(now);
                    log.info("Push 구독 비활성화: userId={}, subscriptionId={}",
                            requestUserId, subscriptionId);
                });
    }

    // ---- private helpers ----

    /**
     * endpoint URI 를 파싱하고 scheme, host 를 검증한다.
     *
     * @param endpoint 검증할 endpoint URL
     * @throws InvalidPushSubscriptionException 파싱 실패, scheme != https, host 공백 시
     */
    private void validateEndpoint(final String endpoint) {
        final URI uri;
        try {
            uri = new URI(endpoint);
        } catch (final URISyntaxException e) {
            throw new InvalidPushSubscriptionException(
                    NotificationErrorCode.NOTIF_004,
                    "endpoint URI 파싱 실패: " + endpoint);
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new InvalidPushSubscriptionException(NotificationErrorCode.NOTIF_005);
        }

        final String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new InvalidPushSubscriptionException(NotificationErrorCode.NOTIF_007);
        }
    }

    /**
     * expirationTime (epoch millis) 을 {@link OffsetDateTime} 으로 변환하고 미래 여부를 검증한다.
     *
     * @param expirationTime epoch milliseconds; null 이면 만료 없음
     * @return 변환된 {@link OffsetDateTime}; null 이면 만료 없음
     * @throws InvalidPushSubscriptionException expirationTime 이 현재 시각보다 과거인 경우
     */
    private OffsetDateTime resolveExpiresAt(final Long expirationTime) {
        if (expirationTime == null) {
            return null;
        }
        final Instant expiresInstant = Instant.ofEpochMilli(expirationTime);
        if (expiresInstant.isBefore(this.clock.instant())) {
            throw new InvalidPushSubscriptionException(NotificationErrorCode.NOTIF_006);
        }
        return expiresInstant.atOffset(ZoneOffset.UTC);
    }
}
