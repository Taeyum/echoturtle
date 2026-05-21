package kr.echoturtle.monolithicapp.auth.event;

import java.time.Instant;
import java.util.UUID;

/**
 * 게스트 사용자가 등록 회원으로 전환(promote)되었을 때 발행하는 인-프로세스 이벤트.
 *
 * <p>{@code ApplicationEventPublisher}로 발행하며, 현재 구독자는 없다 (향후 알림 서비스 연동 예정).</p>
 * <p>설계 근거: 01_architecture.md §5.1</p>
 *
 * @param userId               전환된 사용자 ID
 * @param previousAccountState 전환 전 계정 상태 (예: "GUEST")
 * @param newAccountState      전환 후 계정 상태 (예: "REGISTERED")
 * @param guestIdArchived      보관된 게스트 세션 ID (nullable)
 * @param occurredAt           이벤트 발생 시각
 * @since 2026-04-23
 */
public record UserPromotedEvent(
        UUID userId,
        String previousAccountState,
        String newAccountState,
        UUID guestIdArchived,
        Instant occurredAt
) {

    /**
     * 발생 시각을 현재 시각으로 설정하는 편의 생성자.
     *
     * @param userId               전환된 사용자 ID
     * @param previousAccountState 전환 전 계정 상태
     * @param newAccountState      전환 후 계정 상태
     * @param guestIdArchived      보관된 게스트 세션 ID (nullable)
     * @since 2026-04-23
     */
    public UserPromotedEvent(final UUID userId, final String previousAccountState,
                             final String newAccountState, final UUID guestIdArchived) {
        this(userId, previousAccountState, newAccountState, guestIdArchived, Instant.now());
    }
}
