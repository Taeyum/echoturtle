package kr.echoturtle.notification.application;

import com.fasterxml.jackson.databind.JsonNode;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.notification.common.InvalidNotificationQueryParameterException;
import kr.echoturtle.notification.common.NotificationErrorCode;
import kr.echoturtle.notification.domain.NotificationPreference;
import kr.echoturtle.notification.domain.NotificationPreferenceField;
import kr.echoturtle.notification.infrastructure.persistence.NotificationPreferenceJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 알림 수신 환경설정 비즈니스 로직을 수행한다.
 *
 * <p>사용자가 처음 접근하면 기본값 row 를 생성한다 (idempotent get-or-create).
 * 6개 boolean 필드 화이트리스트 검증 후 변경을 적용한다.</p>
 *
 * <p>트랜잭션 정책: 클래스 레벨 {@code readOnly=true}, 쓰기 메서드에 {@code @Transactional} 별도 선언.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationPreferenceService {

    private final NotificationPreferenceJpaRepository preferenceJpaRepository;
    private final UuidV7Generator uuidV7Generator;
    private final Clock clock;

    /**
     * 환경설정을 조회한다.
     *
     * <p>row 가 없으면 기본값으로 생성한 후 반환한다 (idempotent get-or-create).</p>
     *
     * @param userId 사용자 ID
     * @return 현재 환경설정 뷰
     * @since 2026-05-17
     */
    @Transactional
    public NotificationPreferenceView getOrCreate(final UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");

        final OffsetDateTime now = OffsetDateTime.now(this.clock.withZone(ZoneOffset.UTC));
        final UUID newId = this.uuidV7Generator.next();

        this.preferenceJpaRepository.insertDefaultIfAbsent(newId, userId, now, now);

        final NotificationPreference preference = this.preferenceJpaRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException(
                        "insertDefaultIfAbsent 후 row 가 존재하지 않습니다: userId=" + userId));

        return NotificationPreferenceView.from(preference.snapshot());
    }

    /**
     * 환경설정을 수정한다.
     *
     * <p>row 가 없으면 기본값으로 생성한 후 수정을 적용한다.
     * 지원하지 않는 키, null 값, non-boolean 값은 {@link InvalidNotificationQueryParameterException} 으로 거부된다.</p>
     *
     * @param userId  사용자 ID
     * @param command 변경할 필드와 값
     * @return 변경 후 환경설정 뷰
     * @throws InvalidNotificationQueryParameterException 지원하지 않는 필드 키, null 값, non-boolean 값인 경우
     * @since 2026-05-17
     */
    @Transactional
    public NotificationPreferenceView patch(
            final UUID userId,
            final NotificationPreferencePatchCommand command) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(command, "command must not be null");

        final OffsetDateTime now = OffsetDateTime.now(this.clock.withZone(ZoneOffset.UTC));
        final UUID newId = this.uuidV7Generator.next();

        this.preferenceJpaRepository.insertDefaultIfAbsent(newId, userId, now, now);

        final NotificationPreference preference = this.preferenceJpaRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException(
                        "insertDefaultIfAbsent 후 row 가 존재하지 않습니다: userId=" + userId));

        preference.apply(command.toDomainCommand(), now);

        log.info("환경설정 수정: userId={}", userId);

        return NotificationPreferenceView.from(preference.snapshot());
    }

    /**
     * {@code Map<String, JsonNode>} 를 검증하고 {@link NotificationPreferencePatchCommand} 로 변환한다.
     *
     * <p>다음 경우에 {@link InvalidNotificationQueryParameterException} 을 던진다:
     * <ul>
     *   <li>화이트리스트에 없는 키</li>
     *   <li>값이 null 이거나 JsonNode 가 boolean 이 아닌 경우</li>
     * </ul></p>
     *
     * @param fields API 에서 전달된 필드 맵
     * @return 검증된 PATCH 커맨드
     * @throws InvalidNotificationQueryParameterException 검증 실패 시
     * @since 2026-05-17
     */
    public NotificationPreferencePatchCommand buildCommand(final Map<String, JsonNode> fields) {
        Objects.requireNonNull(fields, "fields must not be null");

        final Map<NotificationPreferenceField, Boolean> validated = new HashMap<>();

        for (final Map.Entry<String, JsonNode> entry : fields.entrySet()) {
            final String key = entry.getKey();
            final JsonNode value = entry.getValue();

            final NotificationPreferenceField field = NotificationPreferenceField.fromKey(key)
                    .orElseThrow(() -> new InvalidNotificationQueryParameterException(
                            NotificationErrorCode.NOTIF_009,
                            "지원하지 않는 환경설정 필드 키: " + key));

            if (value == null || value.isNull()) {
                throw new InvalidNotificationQueryParameterException(
                        NotificationErrorCode.NOTIF_009,
                        "환경설정 필드 값은 null 이 될 수 없습니다: " + key);
            }

            if (!value.isBoolean()) {
                throw new InvalidNotificationQueryParameterException(
                        NotificationErrorCode.NOTIF_009,
                        "환경설정 필드 값은 boolean 이어야 합니다: " + key + " = " + value);
            }

            validated.put(field, value.booleanValue());
        }

        return new NotificationPreferencePatchCommand(
                validated.get(NotificationPreferenceField.RAID_NOTIFICATION_ENABLED),
                validated.get(NotificationPreferenceField.PICKUP_NOTIFICATION_ENABLED),
                validated.get(NotificationPreferenceField.REPORT_NOTIFICATION_ENABLED),
                validated.get(NotificationPreferenceField.SYSTEM_NOTIFICATION_ENABLED),
                validated.get(NotificationPreferenceField.MARKETING_ENABLED),
                validated.get(NotificationPreferenceField.PUSH_NOTIFICATION_ENABLED)
        );
    }
}
