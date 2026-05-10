package kr.echoturtle.notification.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.notification.domain.NotificationPreference;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * NotificationPreference Entity 저장소.
 *
 * <p>사용자 ID가 PK이므로 {@link #findById}와 동일하게 동작하지만
 * 명시적 메서드를 제공하여 호출 의도를 표현한다.</p>
 *
 * @since 2026-05-10
 */
public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, UUID> {

    /**
     * 사용자 ID로 알림 수신 설정을 조회한다.
     *
     * @param userId 사용자 ID
     * @return {@link Optional} 알림 수신 설정
     */
    Optional<NotificationPreference> findByUserId(UUID userId);
}
