package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.cursor.NotificationCursor;
import kr.echoturtle.monolithicapp.notification.application.dto.MarkAllReadResult;
import kr.echoturtle.monolithicapp.notification.application.dto.MarkReadResult;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPage;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationView;
import kr.echoturtle.monolithicapp.notification.application.dto.UnreadCountView;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationQueryParameterException;
import kr.echoturtle.monolithicapp.notification.application.exception.NotificationErrorCode;
import kr.echoturtle.monolithicapp.notification.domain.Notification;
import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.NotificationRepository;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 알림 조회·읽음 처리 서비스.
 *
 * <p>cursor 기반 페이지네이션, 읽지 않은 알림 카운트, 단건 읽음 처리, 일괄 읽음 처리를 제공한다.
 * 일괄 읽음 처리는 TransactionTemplate을 사용하여 500건 chunk로 트랜잭션을 분리한다.</p>
 *
 * @since 2026-04-28
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationQueryService {

    private final NotificationRepository notificationRepository;
    private final PlatformTransactionManager transactionManager;
    private final Clock systemClock;

    /**
     * 알림 목록을 cursor 기반으로 조회한다.
     *
     * <p>size < 1 또는 size > 100이면 {@link InvalidNotificationQueryParameterException}을 던진다.
     * cursorRaw가 null이면 첫 페이지로 간주한다.
     * filter가 null이면 ALL로 처리한다.</p>
     *
     * @param userId    수신자 사용자 ID
     * @param filter    조회 필터 (null이면 ALL)
     * @param cursorRaw Base64URL 인코딩된 cursor 문자열 (null이면 첫 페이지)
     * @param size      페이지 크기 (1~100)
     * @return 알림 페이지 응답
     * @throws InvalidNotificationQueryParameterException size 범위 초과 또는 cursor 변조인 경우
     * @since 2026-04-28
     */
    public NotificationPage list(final UUID userId, final NotificationFilter filter, final String cursorRaw, final int size) {
        Objects.requireNonNull(userId, "userId must not be null");

        if (size < 1 || size > 100) {
            throw new InvalidNotificationQueryParameterException("size는 1~100 사이여야 합니다");
        }

        final NotificationFilter resolvedFilter = filter == null ? NotificationFilter.ALL : filter;
        final NotificationCursor cursor = cursorRaw == null ? null : NotificationCursor.decode(cursorRaw);

        final int fetchSize = size + 1;

        final List<Notification> fetched;
        if (cursor == null) {
            fetched = resolvedFilter == NotificationFilter.UNREAD
                    ? this.notificationRepository.findFirstPageUnread(userId, fetchSize)
                    : this.notificationRepository.findFirstPageAll(userId, fetchSize);
        } else {
            fetched = resolvedFilter == NotificationFilter.UNREAD
                    ? this.notificationRepository.findByCursorUnread(userId, cursor.createdAt(), cursor.id(), fetchSize)
                    : this.notificationRepository.findByCursorAll(userId, cursor.createdAt(), cursor.id(), fetchSize);
        }

        final boolean hasMore = fetched.size() > size;
        final List<Notification> page = hasMore ? fetched.subList(0, size) : fetched;

        final List<NotificationView> items = page.stream()
                .map(NotificationView::from)
                .toList();

        final String nextCursor = hasMore
                ? NotificationCursor.encode(new NotificationCursor(
                        page.get(page.size() - 1).getCreatedAt(),
                        page.get(page.size() - 1).getId()))
                : null;

        return new NotificationPage(items, nextCursor, hasMore);
    }

    /**
     * 읽지 않은 알림 수를 반환한다.
     *
     * @param userId 수신자 사용자 ID
     * @return 읽지 않은 알림 수
     * @since 2026-04-28
     */
    public UnreadCountView unreadCount(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return new UnreadCountView(this.notificationRepository.countByUserIdAndReadAtIsNull(userId));
    }

    /**
     * 단건 알림을 읽음 처리한다.
     *
     * <p>이미 읽은 알림이면 {@code alreadyRead=true}를 반환한다.
     * 알림이 존재하지 않으면 {@link BusinessException}을 던진다.</p>
     *
     * @param userId         수신자 사용자 ID
     * @param notificationId 읽음 처리할 알림 ID
     * @param clock          현재 시각 계산에 사용할 Clock
     * @return 읽음 처리 결과
     * @throws BusinessException 알림이 존재하지 않는 경우 (NOTIF_003)
     * @since 2026-04-28
     */
    @Transactional
    public MarkReadResult markRead(final UUID userId, final UUID notificationId, final Clock clock) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(notificationId, "notificationId must not be null");
        Objects.requireNonNull(clock, "clock must not be null");

        final OffsetDateTime now = OffsetDateTime.now(clock);
        final int updated = this.notificationRepository.markReadIfUnread(notificationId, userId, now);

        if (updated == 1) {
            return new MarkReadResult(notificationId, false);
        }

        // 갱신이 없으면 이미 읽음 또는 존재하지 않음 — fallback 조회
        this.notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new BusinessException(NotificationErrorCode.NOTIF_003));

        return new MarkReadResult(notificationId, true);
    }

    /**
     * 사용자의 모든 읽지 않은 알림을 일괄 읽음 처리한다.
     *
     * <p>500건 chunk로 트랜잭션을 분리하여 처리하며, 모든 chunk는 동일한 {@code now}를 사용한다.
     * 각 chunk는 {@link TransactionTemplate}이 독립 트랜잭션으로 커밋한다.
     * 클래스 레벨 readOnly 트랜잭션이 chunk 쓰기를 방해하지 않도록 {@code NOT_SUPPORTED}로 전파한다.</p>
     *
     * @param userId 사용자 ID
     * @param clock  현재 시각 계산에 사용할 Clock
     * @return 일괄 읽음 처리 결과 (갱신된 총 건수)
     * @since 2026-04-28
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MarkAllReadResult markAllRead(final UUID userId, final Clock clock) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(clock, "clock must not be null");

        final OffsetDateTime now = OffsetDateTime.now(clock);
        final TransactionTemplate txTemplate = new TransactionTemplate(this.transactionManager);

        int totalUpdated = 0;
        while (true) {
            final Integer chunkUpdated = txTemplate.execute(status -> {
                final List<Integer> results = new ArrayList<>();
                results.add(this.notificationRepository.markAllReadChunk(userId, now));
                return results.get(0);
            });

            if (chunkUpdated == null || chunkUpdated == 0) {
                break;
            }
            totalUpdated += chunkUpdated;
        }

        return new MarkAllReadResult(totalUpdated);
    }
}
