package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.application.event.RaidActivatedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCancelledEvent;
import kr.echoturtle.robotcollection.application.event.RaidCompletedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCreatedEvent;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewEntity;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.LifecycleStatus;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.RaidType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * raid_view 테이블의 멱등 upsert 를 담당하는 projection application service.
 *
 * <p>engagement-service 가 {@code turtle.raid.lifecycle.v1} 토픽에 발행한 4 종 lifecycle 이벤트를
 * 소비하여 {@code robot_collection.raid_view} 를 갱신한다.
 * at-least-once 흐름에서 중복 수신은 status update 만 수행하여 멱등성을 보장한다.</p>
 *
 * <p><b>out-of-order 정책</b>: created 이벤트 도달 전 activated/completed/cancelled 이벤트가
 * 먼저 도달하면 {@code raidType} 정보가 payload 에 포함된 경우 upsert 시도하고,
 * {@code raidType} 이 null 인 구버전 payload 는 log.warn 후 skip 한다.
 * (backfill 또는 후속 created 이벤트 도착 시 row 생성됨)</p>
 *
 * @since 2026-05-16
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class RaidViewProjectionService {

    private final RaidViewRepository raidViewRepository;
    private final Clock systemClock;

    /**
     * 레이드 생성 이벤트를 적용하여 raid_view row 를 upsert 한다.
     *
     * <p>row 가 없으면 SCHEDULED 상태로 신규 INSERT 한다.</p>
     *
     * <p><b>out-of-order 보정</b>: 이미 row 가 존재하면 다른 lifecycle 이벤트
     * (activated / completed / cancelled) 가 먼저 도달하여 upsert 된 상태이거나
     * created 가 retry 로 재수신된 경우다. 어느 쪽이든 기존 lifecycle_status 를
     * SCHEDULED 로 downgrade 하지 않는다 — monotonic rule 유지. raidType 만 정합성
     * 검증하여 mismatch 시 경고 로그를 남긴다 (정합 사고 감지).</p>
     *
     * @param event 레이드 생성 이벤트
     * @since 2026-05-16
     */
    public void applyCreated(final RaidCreatedEvent event) {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.raidViewRepository.findById(event.raidId()).ifPresentOrElse(
                existing -> {
                    if (existing.getRaidType() != null
                            && !existing.getRaidType().name().equals(event.raidType())) {
                        log.warn("raid_view created 수신 — 기존 raidType 과 불일치 (정합 사고 의심): "
                                        + "raidId={}, existingRaidType={}, incomingRaidType={}",
                                event.raidId(), existing.getRaidType(), event.raidType());
                    }
                    log.debug("raid_view created 중복 수신 — lifecycle_status 유지 (downgrade 금지): "
                                    + "raidId={}, currentStatus={}",
                            event.raidId(), existing.getLifecycleStatus());
                },
                () -> {
                    final RaidType raidType;
                    try {
                        raidType = RaidType.valueOf(event.raidType());
                    } catch (final IllegalArgumentException | NullPointerException e) {
                        log.warn("raid_view upsert skip — 알 수 없는 raidType: raidId={}, raidType={}",
                                event.raidId(), event.raidType());
                        return;
                    }
                    final RaidViewEntity entity = RaidViewEntity.create(
                            event.raidId(), raidType, LifecycleStatus.SCHEDULED, now);
                    this.raidViewRepository.save(entity);
                    log.debug("raid_view INSERT: raidId={}, raidType={}", event.raidId(), raidType);
                }
        );
    }

    /**
     * 레이드 활성화 이벤트를 적용하여 lifecycle_status 를 ACTIVE 로 갱신한다.
     *
     * @param event 레이드 활성화 이벤트
     * @since 2026-05-16
     */
    public void applyActivated(final RaidActivatedEvent event) {
        this.applyStatus(event.raidId(), event.raidType(), LifecycleStatus.ACTIVE, "activated");
    }

    /**
     * 레이드 완료 이벤트를 적용하여 lifecycle_status 를 COMPLETED 로 갱신한다.
     *
     * @param event 레이드 완료 이벤트
     * @since 2026-05-16
     */
    public void applyCompleted(final RaidCompletedEvent event) {
        this.applyStatus(event.raidId(), event.raidType(), LifecycleStatus.COMPLETED, "completed");
    }

    /**
     * 레이드 취소 이벤트를 적용하여 lifecycle_status 를 CANCELLED 로 갱신한다.
     *
     * @param event 레이드 취소 이벤트
     * @since 2026-05-16
     */
    public void applyCancelled(final RaidCancelledEvent event) {
        this.applyStatus(event.raidId(), event.raidType(), LifecycleStatus.CANCELLED, "cancelled");
    }

    /**
     * raid_view 의 lifecycle_status 를 지정 상태로 갱신한다.
     *
     * <p>row 가 없으면 {@code raidType} payload 를 사용하여 upsert 를 시도한다.
     * {@code raidType} 이 null 이거나 알 수 없는 값이면 out-of-order / 구버전 payload 로 판단하고
     * log.warn 후 skip 한다.</p>
     *
     * @param raidId       레이드 ID
     * @param raidTypeStr  payload 에서 추출한 raidType 문자열 (null 허용)
     * @param targetStatus 적용할 상태
     * @param action       로그 식별자
     */
    private void applyStatus(
            final UUID raidId,
            final String raidTypeStr,
            final LifecycleStatus targetStatus,
            final String action) {
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);
        this.raidViewRepository.findById(raidId).ifPresentOrElse(
                existing -> {
                    existing.applyLifecycleStatus(targetStatus, now);
                    log.debug("raid_view {} status 갱신: raidId={}, status={}", action, raidId, targetStatus);
                },
                () -> {
                    if (raidTypeStr == null) {
                        log.warn("raid_view {} skip — row 부재 + raidType null (out-of-order 또는 backfill 누락): raidId={}",
                                action, raidId);
                        return;
                    }
                    final RaidType raidType;
                    try {
                        raidType = RaidType.valueOf(raidTypeStr);
                    } catch (final IllegalArgumentException e) {
                        log.warn("raid_view {} skip — 알 수 없는 raidType: raidId={}, raidType={}",
                                action, raidId, raidTypeStr);
                        return;
                    }
                    final RaidViewEntity entity = RaidViewEntity.create(raidId, raidType, targetStatus, now);
                    this.raidViewRepository.save(entity);
                    log.info("raid_view out-of-order upsert — action={}, raidId={}, raidType={}, status={}",
                            action, raidId, raidType, targetStatus);
                }
        );
    }
}
