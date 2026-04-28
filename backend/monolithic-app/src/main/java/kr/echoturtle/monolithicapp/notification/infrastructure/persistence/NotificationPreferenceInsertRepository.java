package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 알림 토글 기본값 lazy insert 전용 인터페이스.
 *
 * <p>{@code ON CONFLICT (user_id) DO NOTHING}을 사용하여 최초 1회만 row를 생성한다.
 * 여러 스레드가 동시에 호출해도 DB 레벨에서 1건만 삽입된다.</p>
 *
 * @since 2026-04-28
 */
public interface NotificationPreferenceInsertRepository {

    /**
     * 해당 사용자의 알림 토글 기본값 row가 없는 경우에만 삽입한다.
     *
     * @param userId 사용자 ID
     * @param now    생성/수정 시각
     * @return 삽입된 행 수 (0 또는 1)
     * @since 2026-04-28
     */
    int insertDefaultIfAbsent(UUID userId, OffsetDateTime now);
}
