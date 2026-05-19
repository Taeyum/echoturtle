package kr.echoturtle.chatmedia.infrastructure.kafka;

import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.domain.Photo;
import kr.echoturtle.chatmedia.infrastructure.kafka.event.ChatMessagePostedPayload;
import kr.echoturtle.chatmedia.infrastructure.kafka.event.PhotoConfirmedPayload;
import kr.echoturtle.chatmedia.infrastructure.kafka.event.PhotoDeletedPayload;
import kr.echoturtle.chatmedia.infrastructure.kafka.event.PhotoStorageDeleteRequestedPayload;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.event.CloudEventEnvelope;
import kr.echoturtle.common.event.OutboxPublisher;
import kr.echoturtle.common.event.TurtleTopics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;

/**
 * chat-media-service Outbox 기반 이벤트 발행 컴포넌트.
 *
 * <p>도메인 트랜잭션 안에서 Outbox 레코드를 INSERT 하며 Kafka 직접 발행은 수행하지 않는다.
 * {@link PollingOutboxRelay} 가 afterCommit trigger 또는 polling 으로 실제 Kafka 발행을 처리한다.</p>
 *
 * <p>발행 토픽:
 * <ul>
 *   <li>{@code turtle.photo.uploaded.v1} — 사진 confirm 완료 이벤트</li>
 *   <li>{@code turtle.message.sent.v1} — 채팅 메시지 발송 이벤트</li>
 * </ul>
 * </p>
 *
 * <p><b>주의</b>: 본 컴포넌트는 {@link OutboxPublisher#publish} 를 호출하므로
 * 호출자는 반드시 도메인 트랜잭션 안에서 호출해야 한다.
 * 트랜잭션 없이 호출하면 {@code MANDATORY} 전파 전략으로 인해 즉시 예외가 발생한다.</p>
 *
 * @since 2026-05-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMediaEventPublisher {

    /** photo confirm 이벤트 CloudEvents type. */
    public static final String CE_TYPE_PHOTO_CONFIRMED = "turtle.photo.confirmed.v1";

    /** chat message 발송 이벤트 CloudEvents type. */
    public static final String CE_TYPE_MESSAGE_POSTED = "turtle.message.posted.v1";

    /** photo soft delete 이벤트 CloudEvents type. */
    public static final String CE_TYPE_PHOTO_DELETED = "turtle.photo.deleted.v1";

    /** photo storage delete 요청 이벤트 CloudEvents type. */
    public static final String CE_TYPE_PHOTO_STORAGE_DELETE_REQUESTED = "turtle.photo.storage-delete-requested.v1";

    /** CloudEvents source — /turtle/{service-name} 형식. */
    private static final String CE_SOURCE = "/turtle/chat-media-service";

    private final OutboxPublisher outboxPublisher;
    private final UuidV7Generator uuidV7Generator;

    /**
     * 사진 confirm 완료 이벤트를 Outbox 에 저장한다.
     *
     * <p>호출자는 반드시 도메인 트랜잭션 안에서 호출해야 한다.
     * payload 에는 photoId, raidId, uploaderId, objectKey, visibility, confirmedAt 을 포함한다.
     * {@code trashType} 필드는 binary 호환성 위해 record 시그니처에 유지하되 null 로 발행한다 —
     * monolithic 처럼 chat-media 는 사진 분류 책임을 갖지 않으며,
     * downstream consumer (user-service NotificationEventConsumer) 도 trashType 을 무시한다.</p>
     *
     * @param photo 확정된 Photo 도메인 객체
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션 없는 경우
     * @since 2026-05-12
     */
    public void publishPhotoConfirmed(final Photo photo) {
        Objects.requireNonNull(photo, "photo는 필수입니다");

        final Instant confirmedAt = Instant.now();
        final PhotoConfirmedPayload payload = new PhotoConfirmedPayload(
                photo.getId(),
                photo.getRaidId(),
                photo.getUploaderId(),
                photo.getObjectKey(),
                null,
                photo.getVisibility(),
                confirmedAt
        );

        final String eventId = this.uuidV7Generator.next().toString();
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                CE_SOURCE,
                CE_TYPE_PHOTO_CONFIRMED,
                OffsetDateTime.ofInstant(confirmedAt, ZoneOffset.UTC),
                payload
        );

        this.outboxPublisher.publish(
                "Photo",
                photo.getId(),
                TurtleTopics.PHOTO_UPLOADED_V1,
                envelope,
                photo.getRaidId().toString(),
                null,
                null
        );

        log.debug("photo.confirmed 이벤트 outbox 등록 — photoId={}, raidId={}", photo.getId(), photo.getRaidId());
    }

    /**
     * 채팅 메시지 발송 이벤트를 Outbox 에 저장한다.
     *
     * <p>호출자는 반드시 도메인 트랜잭션 안에서 호출해야 한다.</p>
     *
     * @param message 저장된 ChatMessage 도메인 객체
     * @throws org.springframework.transaction.IllegalTransactionStateException 호출자 트랜잭션 없는 경우
     * @since 2026-05-12
     */
    public void publishMessagePosted(final ChatMessage message) {
        Objects.requireNonNull(message, "message는 필수입니다");

        final ChatMessagePostedPayload payload = new ChatMessagePostedPayload(
                message.getId(),
                message.getRaidId(),
                message.getSenderId(),
                message.getSenderNickname(),
                message.getContent(),
                message.getSentAt()
        );

        final String eventId = this.uuidV7Generator.next().toString();
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                CE_SOURCE,
                CE_TYPE_MESSAGE_POSTED,
                OffsetDateTime.ofInstant(message.getSentAt(), ZoneOffset.UTC),
                payload
        );

        this.outboxPublisher.publish(
                "ChatMessage",
                message.getId(),
                TurtleTopics.MESSAGE_SENT_V1,
                envelope,
                message.getRaidId().toString(),
                null,
                null
        );

        log.debug("chat.message.posted 이벤트 outbox 등록 — messageId={}, raidId={}", message.getId(), message.getRaidId());
    }

    /**
     * 사진 soft delete 이벤트를 Outbox 에 저장한다.
     *
     * @param photo 삭제 요청 상태로 저장된 Photo
     * @since 2026-05-13
     */
    public void publishPhotoDeleted(final Photo photo) {
        Objects.requireNonNull(photo, "photo는 필수입니다");

        final PhotoDeletedPayload payload = new PhotoDeletedPayload(
                photo.getId(),
                photo.getRaidId(),
                photo.getUploaderId(),
                photo.getDeletedBy(),
                photo.getDeletedAt()
        );

        final String eventId = this.uuidV7Generator.next().toString();
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                CE_SOURCE,
                CE_TYPE_PHOTO_DELETED,
                OffsetDateTime.ofInstant(photo.getDeletedAt(), ZoneOffset.UTC),
                payload
        );

        this.outboxPublisher.publish(
                "Photo",
                photo.getId(),
                TurtleTopics.PHOTO_DELETED_V1,
                envelope,
                photo.getRaidId().toString(),
                null,
                null
        );

        log.debug("photo.deleted 이벤트 outbox 등록 — photoId={}, raidId={}", photo.getId(), photo.getRaidId());
    }

    /**
     * 사진 object storage 삭제 요청 이벤트를 Outbox 에 저장한다.
     *
     * @param photo 삭제 요청 상태로 저장된 Photo
     * @since 2026-05-13
     */
    public void publishPhotoStorageDeleteRequested(final Photo photo) {
        Objects.requireNonNull(photo, "photo는 필수입니다");

        final PhotoStorageDeleteRequestedPayload payload = new PhotoStorageDeleteRequestedPayload(
                photo.getId(),
                photo.getRaidId(),
                photo.getObjectKey(),
                photo.getDeletedAt()
        );

        final String eventId = this.uuidV7Generator.next().toString();
        final CloudEventEnvelope envelope = CloudEventEnvelope.of(
                eventId,
                CE_SOURCE,
                CE_TYPE_PHOTO_STORAGE_DELETE_REQUESTED,
                OffsetDateTime.ofInstant(photo.getDeletedAt(), ZoneOffset.UTC),
                payload
        );

        this.outboxPublisher.publish(
                "Photo",
                photo.getId(),
                TurtleTopics.PHOTO_STORAGE_DELETE_REQUESTED_V1,
                envelope,
                photo.getId(),
                null,
                null
        );

        log.debug("photo.storage-delete-requested 이벤트 outbox 등록 — photoId={}", photo.getId());
    }
}
