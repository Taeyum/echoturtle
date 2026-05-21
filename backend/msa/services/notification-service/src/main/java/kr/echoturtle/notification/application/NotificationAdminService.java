package kr.echoturtle.notification.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.notification.domain.Notification;
import kr.echoturtle.notification.infrastructure.persistence.NotificationJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Admin 알림 발송 비즈니스 로직을 수행한다.
 *
 * <p>dedup_key 기준 중복 발송을 방지하며, 동일 키가 존재하면 기존 알림 ID 를 반환하고
 * 신규 발송이 없음을 나타내는 {@link CreateNotificationResult.Existing} 을 반환한다.</p>
 *
 * <p>payload 에 {@code v} 키가 없으면 {@code v: 1} 을 자동 추가하여 스키마 버전을 보장한다.</p>
 *
 * <p>트랜잭션 정책: 클래스 레벨 {@code readOnly=true}, 쓰기 메서드에 {@code @Transactional} 별도 선언.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class NotificationAdminService {

    private final NotificationJpaRepository notificationJpaRepository;
    private final UuidV7Generator uuidV7Generator;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    /**
     * 알림을 생성한다.
     *
     * <p>dedup_key 가 이미 존재하면 신규 발송 없이 기존 알림 ID 를 반환한다.
     * dedup_key 는 {@code type:userId:title} 의 SHA-256 해시로 자동 생성된다.</p>
     *
     * @param command 알림 생성 커맨드
     * @return 신규 발송이면 {@link CreateNotificationResult.Inserted}, 중복이면 {@link CreateNotificationResult.Existing}
     * @since 2026-05-17
     */
    @Transactional
    public CreateNotificationResult create(final CreateNotificationCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        final String dedupKey = buildDedupKey(command);
        final Optional<Notification> existing = this.notificationJpaRepository.findByDedupKey(dedupKey);

        if (existing.isPresent()) {
            log.info("알림 dedup 처리: userId={}, dedupKey={}", command.userId(), dedupKey);
            return new CreateNotificationResult.Existing(existing.get().getId());
        }

        final UUID newId = this.uuidV7Generator.next();
        final OffsetDateTime now = OffsetDateTime.now(this.clock.withZone(ZoneOffset.UTC));
        final JsonNode payloadNode = buildPayload(command.payload());

        final Notification notification = Notification.create(
                newId,
                command.userId(),
                command.type(),
                command.title(),
                command.body(),
                command.linkUrl(),
                payloadNode,
                dedupKey,
                now
        );

        this.notificationJpaRepository.save(notification);

        log.info("알림 신규 발송: notificationId={}, userId={}, type={}",
                newId, command.userId(), command.type());

        return new CreateNotificationResult.Inserted(newId);
    }

    // ---- private helpers ----

    /**
     * 커맨드 필드로 dedup_key 를 생성한다.
     *
     * <p>{@code type|userId|title} 형식의 문자열을 hex 로 변환하여 사용한다.</p>
     *
     * @param command 알림 생성 커맨드
     * @return dedup 키 문자열
     */
    private String buildDedupKey(final CreateNotificationCommand command) {
        final String raw = command.type() + "|" + command.userId() + "|" + command.title();
        try {
            final java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            final byte[] hash = md.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            final StringBuilder hex = new StringBuilder(64);
            for (final byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (final java.security.NoSuchAlgorithmException e) {
            // SHA-256 은 Java 표준으로 항상 존재하므로 실제로는 발생하지 않는다.
            throw new IllegalStateException("SHA-256 알고리즘을 찾을 수 없습니다", e);
        }
    }

    /**
     * 커맨드의 payload 맵을 JsonNode 로 변환하고, {@code v} 키가 없으면 추가한다.
     *
     * @param payloadMap API 에서 전달된 payload 맵; null 이면 빈 맵
     * @return v 키가 보장된 JsonNode
     */
    private JsonNode buildPayload(final Map<String, Object> payloadMap) {
        final ObjectNode node;
        if (payloadMap == null || payloadMap.isEmpty()) {
            node = this.objectMapper.createObjectNode();
        } else {
            node = this.objectMapper.valueToTree(payloadMap);
        }

        if (!node.has("v")) {
            node.put("v", 1);
        }

        return node;
    }
}
