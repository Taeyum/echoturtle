package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateCommand;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateResult;
import kr.echoturtle.monolithicapp.notification.application.exception.InvalidNotificationCreateRequestException;
import kr.echoturtle.monolithicapp.notification.application.port.CreateInAppCommand;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationCommandPort;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationId;
import kr.echoturtle.monolithicapp.notification.domain.NotificationType;
import kr.echoturtle.monolithicapp.user.application.AdminAuthorizationGuard;
import kr.echoturtle.monolithicapp.user.application.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 관리자 알림 생성 서비스.
 *
 * <p>HTTP 테스트와 운영 보조 용도의 수동 알림 생성을 담당한다.
 * 호출자는 SUPER_ADMIN 이어야 하며, 토큰 claim 외에 DB 현재 role도 재검증한다.</p>
 *
 * @since 2026-05-07
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationAdminService {

    private final AdminAuthorizationGuard adminAuthorizationGuard;
    private final UserService userService;
    private final NotificationCommandPort notificationCommandPort;

    /**
     * 수신자에게 인앱 알림을 생성한다.
     *
     * @param requesterId 요청자 사용자 ID
     * @param command     알림 생성 커맨드
     * @return 생성 결과
     * @throws InvalidNotificationCreateRequestException type 또는 payload가 유효하지 않은 경우
     * @since 2026-05-07
     */
    @Transactional
    public NotificationCreateResult create(final UUID requesterId, final NotificationCreateCommand command) {
        Objects.requireNonNull(requesterId, "requesterId must not be null");
        Objects.requireNonNull(command, "command must not be null");

        this.adminAuthorizationGuard.requireCurrentSuperAdmin(requesterId);
        this.userService.findById(command.userId());

        final NotificationType type = resolveType(command.type());
        final Map<String, Object> payload = normalizePayload(command.payload());

        try {
            final Optional<NotificationId> notificationId = this.notificationCommandPort.createInApp(
                    new CreateInAppCommand(
                            command.userId(),
                            type,
                            command.title(),
                            command.body(),
                            command.linkUrl(),
                            payload
                    ));
            return notificationId
                    .map(id -> new NotificationCreateResult(id.value(), true))
                    .orElseGet(() -> new NotificationCreateResult(null, false));
        } catch (final IllegalArgumentException e) {
            throw new InvalidNotificationCreateRequestException(e.getMessage());
        }
    }

    private NotificationType resolveType(final String rawType) {
        if (rawType == null || rawType.isBlank()) {
            throw new InvalidNotificationCreateRequestException("알림 유형은 필수입니다");
        }
        try {
            return NotificationType.valueOf(rawType.strip().toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            throw new InvalidNotificationCreateRequestException(
                    "지원하지 않는 알림 유형입니다: " + rawType);
        }
    }

    private Map<String, Object> normalizePayload(final Map<String, Object> payload) {
        if (payload == null) {
            return Map.of();
        }
        return new LinkedHashMap<>(payload);
    }
}
