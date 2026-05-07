package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 발송 대상 활성 구독 조회 단독 책임 service.
 *
 * <p>{@link WebPushFanoutService} 가 외부 HTTP 호출 직전에 본 service 를 호출한다.
 * orchestrator 가 트랜잭션을 열지 않으므로 본 service 가 자체 read-only 트랜잭션을 보유한다.</p>
 *
 * @since 2026-05-07
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PushSubscriptionTargetQueryService {

    private final PushSubscriptionJpaRepository repository;

    /**
     * 사용자의 활성 구독 목록을 조회한다.
     *
     * <p>{@code disabledAt IS NULL} 이고 {@code expiresAt} 이 존재하면 {@code now} 이후인 것만 반환한다.</p>
     *
     * @param userId 사용자 ID
     * @param now    만료 기준 시각
     * @return 활성 구독 목록; 없으면 빈 리스트
     */
    public List<PushSubscription> findActiveByUserId(final UUID userId, final OffsetDateTime now) {
        return this.repository.findActiveByUserId(userId, now);
    }
}
