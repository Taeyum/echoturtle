package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.api.dto.ActivityLogResponse;
import kr.echoturtle.engagement.domain.ActivityLog;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 활동 로그 조회 서비스 — UUIDv7 cursor pagination 기반 조회를 담당한다.
 *
 * <p>size + 1 개를 조회하여 nextCursor 존재 여부를 판단한다.
 * 결과가 size 보다 크면 마지막 항목의 id 를 nextCursor 로 반환하고,
 * size 이하이면 nextCursor 를 null 로 반환한다.</p>
 *
 * @since 2026-05-17
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActivityLogQueryService {

    private static final int MAX_SIZE = 100;

    private final ActivityLogRepository activityLogRepository;

    /**
     * 사용자 활동 로그를 cursor pagination 으로 조회한다.
     *
     * <p>cursor 가 null 이면 최신부터 조회하고,
     * cursor 가 존재하면 해당 id 이전 항목부터 조회한다.</p>
     *
     * @param userId 사용자 ID
     * @param cursor cursor ID (null 이면 처음부터)
     * @param size   페이지 크기 (1 이상 100 이하)
     * @return cursor pagination 응답
     * @since 2026-05-17
     */
    public ActivityLogResponse.Cursor findByUserId(
            final UUID userId, final UUID cursor, final int size) {
        Objects.requireNonNull(userId, "userId must not be null");
        final int effectiveSize = Math.min(Math.max(size, 1), MAX_SIZE);

        // size + 1 개 조회하여 다음 페이지 존재 여부 판단
        final List<ActivityLog> fetched = this.activityLogRepository
                .findByUserIdWithCursor(userId, cursor, effectiveSize + 1);

        final boolean hasNext = fetched.size() > effectiveSize;
        final List<ActivityLog> items = hasNext
                ? fetched.subList(0, effectiveSize)
                : fetched;

        final UUID nextCursor = hasNext
                ? items.get(items.size() - 1).getId()
                : null;

        final List<ActivityLogResponse.Item> responseItems = items.stream()
                .map(ActivityLogResponse.Item::from)
                .toList();

        return new ActivityLogResponse.Cursor(responseItems, nextCursor);
    }
}
