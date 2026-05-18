package kr.echoturtle.user.application;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.user.domain.User;
import kr.echoturtle.user.domain.UserGuestClaim;
import kr.echoturtle.user.infrastructure.persistence.UserGuestClaimRepository;
import kr.echoturtle.user.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게스트 자격 흡수(claim) 유스케이스를 처리한다.
 *
 * <p>처리 흐름:</p>
 * <ol>
 *   <li>userId로 REGISTERED 사용자 존재 여부 검증</li>
 *   <li>(userId, guestUserId) 기존 흡수 이력 조회 — idempotent 처리</li>
 *   <li>새 이력이면 {@link UserGuestClaim} 저장</li>
 *   <li>User.claimedAt 갱신 + {@code user.guest.claimed.v1} Outbox 이벤트 발행</li>
 * </ol>
 *
 * <p>트랜잭션 경계: 단일 claim 이력 INSERT + User 업데이트 + Outbox INSERT = 단일 트랜잭션.
 * 외부 HTTP 호출이 없으므로 {@code @Transactional}을 선언한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserClaimService {

    private final UserRepository userRepository;
    private final UserGuestClaimRepository guestClaimRepository;
    private final UuidV7Generator uuidV7Generator;
    private final OutboxPublisher outboxPublisher;
    private final Clock clock;

    /**
     * 게스트 자격을 등록 사용자에 흡수한다.
     *
     * <p>동일 (userId, guestUserId) 쌍으로 재호출 시 기존 이력을 그대로 반환한다 (idempotent).
     * guestUserId에 해당하는 사용자 존재 여부는 검증하지 않는다
     * (게스트 사용자는 이미 auth-service에서 verified).</p>
     *
     * @param userId      자격을 흡수할 REGISTERED 사용자 ID
     * @param guestUserId 흡수 대상 게스트 사용자 ID
     * @return 자격 흡수 결과
     * @throws BusinessException userId 사용자가 없거나 REGISTERED 상태가 아닌 경우
     */
    @Transactional
    public ClaimResult claim(final UUID userId, final UUID guestUserId) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(guestUserId, "guestUserId must not be null");

        final User user = this.userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        user.validateCanClaimGuest();

        // idempotency 확인
        final Optional<UserGuestClaim> existing =
                this.guestClaimRepository.findByUserIdAndGuestUserId(userId, guestUserId);
        if (existing.isPresent()) {
            log.info("이미 흡수된 게스트 자격 — idempotent 처리: userId={}, guestUserId={}", userId, guestUserId);
            return new ClaimResult(userId, guestUserId, true);
        }

        // 신규 흡수 이력 기록
        final UserGuestClaim claim = UserGuestClaim.create(
                this.uuidV7Generator.next(), userId, guestUserId);
        this.guestClaimRepository.save(claim);

        // User.claimedAt 갱신
        user.markClaimed(claim.getClaimedAt().toInstant());

        // Outbox 이벤트 발행
        publishGuestClaimedEvent(userId, guestUserId, claim.getClaimedAt());

        log.info("게스트 자격 흡수 완료: userId={}, guestUserId={}", userId, guestUserId);
        return new ClaimResult(userId, guestUserId, true);
    }

    /**
     * Outbox 패턴으로 user.guest.claimed.v1 이벤트를 발행한다.
     *
     * <p>트랜잭션 안에서만 호출해야 한다 (OutboxPublisher의 MANDATORY 전파 전략).
     * MR 5에서 engagement-service / robot-collection-service가 이 이벤트를 consume한다.</p>
     */
    private void publishGuestClaimedEvent(
            final UUID userId, final UUID guestUserId, final OffsetDateTime claimedAt) {
        final GuestClaimedPayload payload = new GuestClaimedPayload(userId, guestUserId, claimedAt);
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                this.uuidV7Generator.next().toString(),
                "/turtle/user-service",
                "turtle.user.guest.claimed.v1",
                OffsetDateTime.now(this.clock),
                payload
        );
        this.outboxPublisher.publish(
                "UserGuestClaim",
                userId.toString(),
                envelope,
                userId.toString(),
                null,
                null
        );
    }

    /**
     * 게스트 자격 흡수 결과 DTO.
     *
     * @param userId                 자격을 흡수한 등록 사용자 ID
     * @param claimedGuestId         흡수된 게스트 사용자 ID
     * @param invalidateGuestSession GUEST_SESSION 쿠키를 만료시켜야 하는지 여부
     */
    public record ClaimResult(
            UUID userId,
            UUID claimedGuestId,
            boolean invalidateGuestSession
    ) {}

    /**
     * user.guest.claimed.v1 이벤트 페이로드.
     *
     * @param userId      자격을 흡수한 등록 사용자 ID
     * @param guestUserId 흡수된 게스트 사용자 ID
     * @param claimedAt   흡수 처리 시각
     */
    public record GuestClaimedPayload(UUID userId, UUID guestUserId, OffsetDateTime claimedAt) {}
}
