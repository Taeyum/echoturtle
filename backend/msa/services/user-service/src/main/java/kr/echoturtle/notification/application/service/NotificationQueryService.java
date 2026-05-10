package kr.echoturtle.notification.application.service;

import java.util.Objects;
import java.util.UUID;
import kr.echoturtle.notification.domain.Notification;
import kr.echoturtle.notification.domain.NotificationPreference;
import kr.echoturtle.notification.infrastructure.persistence.NotificationPreferenceRepository;
import kr.echoturtle.notification.infrastructure.persistence.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Notification 도메인 읽기(Query) 유스케이스를 처리한다.
 *
 * <p>수신함 조회, 읽지 않은 수 조회, 알림 수신 설정 조회를 제공한다.
 * 클래스 레벨 {@code @Transactional(readOnly = true)}로 선언하여
 * 모든 메서드가 읽기 전용 트랜잭션에서 실행된다.</p>
 *
 * @since 2026-05-10
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationQueryService {

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;

    /**
     * 수신자의 알림 수신함을 페이지로 조회한다.
     *
     * @param recipientId 수신자 사용자 ID
     * @param pageable    페이징 정보
     * @return 알림 페이지 (생성 시각 역순)
     */
    public Page<Notification> findInbox(UUID recipientId, Pageable pageable) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        return this.notificationRepository
            .findByRecipientIdOrderByCreatedAtDesc(recipientId, pageable);
    }

    /**
     * 수신자의 읽지 않은 알림 수를 조회한다.
     *
     * @param recipientId 수신자 사용자 ID
     * @return 읽지 않은 알림 수
     */
    public long countUnread(UUID recipientId) {
        Objects.requireNonNull(recipientId, "recipientId must not be null");
        return this.notificationRepository.countByRecipientIdAndReadFalse(recipientId);
    }

    /**
     * 사용자의 알림 수신 설정을 조회한다.
     *
     * <p>설정이 없으면 기본값(모두 활성)을 반환한다. DB에 저장하지 않는다.</p>
     *
     * @param userId 사용자 ID
     * @return 알림 수신 설정
     */
    public NotificationPreference findPreference(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return this.preferenceRepository.findByUserId(userId)
            .orElseGet(() -> NotificationPreference.createDefault(userId));
    }
}
