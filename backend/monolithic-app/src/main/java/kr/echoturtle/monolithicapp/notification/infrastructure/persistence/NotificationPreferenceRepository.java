package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import kr.echoturtle.monolithicapp.notification.domain.NotificationPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * 알림 토글 설정 JPA 리포지토리.
 *
 * @since 2026-04-28
 */
public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, UUID> {
}
