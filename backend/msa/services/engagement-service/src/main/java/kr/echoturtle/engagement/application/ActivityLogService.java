package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 사용자 활동 로그 read / write 서비스.
 *
 * <p>read 흐름은 {@link #getMyActivities} 가 UUIDv7 cursor 기반 페이지네이션을 수행하며
 * monolithic {@code TurtleStatsService#getMyActivities} 와 동일한 알고리즘
 * (limit clamp + limit+1 fetch + hasNext + nextCursor) 을 따른다.</p>
 *
 * <p>write 흐름은 {@link #record} 가 ActivityLog row 1건을 적재한다. dedup_key 가
 * 명시된 경우 partial unique index 위반을 silent skip 으로 처리하여 멱등성을
 * 보장한다. monolithic {@code TurtleExperienceService#awardExperience} 와 동일한
 * 패턴이다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActivityLogService {

    static final int MIN_LIMIT = 1;
    static final int MAX_LIMIT = 100;

    private final ActivityLogRepository activityLogRepository;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 내 활동 기록을 UUIDv7 cursor 페이지로 조회한다.
     *
     * <p>{@code limit} 은 1~100 범위로 보정되며 그 외 값은 clamp 된다. cursor 가
     * null 이면 첫 페이지, non-null 이면 해당 cursor 이전 항목을 조회한다.
     * limit+1 건을 fetch 하여 hasNext 를 판정하고 초과분을 제거한 뒤
     * 마지막 항목의 id 를 nextCursor 로 반환한다.</p>
     *
     * @param userId 사용자 ID
     * @param cursor 이전 페이지의 마지막 로그 ID (UUIDv7, 첫 페이지면 null)
     * @param limit  페이지당 최대 건수 (1~100, 범위 밖이면 clamp)
     * @return cursor 페이지 결과
     * @since 2026-05-19
     */
    public Page getMyActivities(final UUID userId, final UUID cursor, final int limit) {
        Objects.requireNonNull(userId, "userId must not be null");

        final int safeLimit = Math.min(Math.max(limit, MIN_LIMIT), MAX_LIMIT);
        final Limit fetchLimit = Limit.of(safeLimit + 1);

        final List<ActivityLog> raw = (cursor == null)
                ? this.activityLogRepository.findByUserIdOrderByIdDesc(userId, fetchLimit)
                : this.activityLogRepository.findByUserIdAndIdLessThanOrderByIdDesc(userId, cursor, fetchLimit);

        final boolean hasNext = raw.size() > safeLimit;
        final List<ActivityLog> truncated = hasNext ? raw.subList(0, safeLimit) : raw;
        final UUID nextCursor = hasNext ? truncated.get(truncated.size() - 1).getId() : null;

        return new Page(List.copyOf(truncated), nextCursor, hasNext);
    }

    /**
     * 활동 로그 1건을 적재한다.
     *
     * <p>{@code dedupKey} 가 비어있지 않은 경우 partial unique index 가 동작하며,
     * 이미 동일 dedup_key 가 적재되어 있다면 {@link DataIntegrityViolationException}
     * 이 발생한다. 본 메서드는 그 예외를 silent skip 으로 처리하여 호출자 흐름이
     * 깨지지 않게 한다 (멱등성). dedup_key 가 null 이면 항상 새 row 가 적재된다.</p>
     *
     * <p>{@code earnedPoints} 는 응답 단계의 mypage description 생성 분기
     * (예: ≥25 → "참여 신청 + QR 인증 보상 지급") 에 사용된다. GUEST 적재 케이스는
     * 호출자가 BR-RAID-007 에 따라 본 메서드를 호출하지 않도록 분기한다.</p>
     *
     * @param userId       사용자 ID
     * @param activityType 활동 유형
     * @param refId        참조 도메인 객체 ID (nullable)
     * @param description  활동 설명 (nullable, 255자 이내)
     * @param dedupKey     멱등성 키 (nullable, 255자 이내)
     * @param earnedPoints 적재 시점 부여 포인트 (0 이상)
     * @param occurredAt   활동 발생 시각 (null → 현재 시각)
     * @return 적재 성공 여부 — false 이면 중복으로 silent skip
     * @since 2026-05-19
     */
    @Transactional
    public boolean record(
            final UUID userId,
            final ActivityType activityType,
            final UUID refId,
            final String description,
            final String dedupKey,
            final int earnedPoints,
            final OffsetDateTime occurredAt
    ) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(activityType, "activityType must not be null");

        final ActivityLog entity = ActivityLog.builder()
                .id(this.uuidV7Generator.next())
                .userId(userId)
                .activityType(activityType)
                .refId(refId)
                .description(description)
                .dedupKey(dedupKey)
                .earnedPoints(earnedPoints)
                .occurredAt(occurredAt)
                .build();

        try {
            this.activityLogRepository.saveAndFlush(entity);
            return true;
        } catch (final DataIntegrityViolationException e) {
            log.info("activity_log 중복 적재 SKIP — userId={}, type={}, dedupKey={}",
                    userId, activityType, dedupKey);
            return false;
        }
    }

    /**
     * cursor 페이지 결과 — controller 응답 DTO 로 그대로 변환하기 위한 형태.
     *
     * @param items      페이지 내 항목 (id 내림차순, 도메인 엔티티 그대로)
     * @param nextCursor 다음 페이지 cursor (UUIDv7, 마지막 페이지면 null)
     * @param hasNext    다음 페이지 존재 여부
     * @since 2026-05-19
     */
    public record Page(List<ActivityLog> items, UUID nextCursor, boolean hasNext) {
    }
}
