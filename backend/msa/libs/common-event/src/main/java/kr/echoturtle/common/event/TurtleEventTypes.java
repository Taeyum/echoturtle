package kr.echoturtle.common.event;

/**
 * CloudEvents {@code ce_type} 헤더 값 상수.
 *
 * <p>{@link TurtleTopics} 와 paired SSoT 로, Kafka topic (broker destination) 과
 * CloudEvents type (event semantics) 을 분리 정의한다. 한 topic 에 여러 ce_type 이
 * 동거할 수 있다 (예: {@link TurtleTopics#RAID_LIFECYCLE_V1} 토픽 안에
 * {@link #RAID_CREATED_V1}, {@link #RAID_ACTIVATED_V1}, {@link #RAID_COMPLETED_V1},
 * {@link #RAID_CANCELLED_V1} 이 모두 들어간다).</p>
 *
 * <p>모든 상수는 {@code turtle.{domain}.{action}.v{version}} 패턴을 따르며
 * {@code registry.yaml} 의 {@code cloud_event_types} 섹션을 상수화한 SSoT 다.
 * publisher (Outbox 발행 측) 와 consumer ({@code @KafkaListener} 검증 측)
 * 양쪽이 동일 상수를 참조해 type-safe 한 contract 를 유지한다.</p>
 *
 * @since 2026-05-15
 */
public final class TurtleEventTypes {

    private TurtleEventTypes() {
        // 유틸리티 클래스 — 인스턴스 생성 금지
    }

    /**
     * 레이드 생성 이벤트.
     *
     * <p>{@link TurtleTopics#RAID_LIFECYCLE_V1} 토픽으로 발행된다.</p>
     */
    public static final String RAID_CREATED_V1 = "turtle.raid.created.v1";

    /**
     * 레이드 활성화(시작) 이벤트.
     *
     * <p>{@link TurtleTopics#RAID_LIFECYCLE_V1} 토픽으로 발행된다.</p>
     */
    public static final String RAID_ACTIVATED_V1 = "turtle.raid.activated.v1";

    /**
     * 레이드 완료 이벤트.
     *
     * <p>{@link TurtleTopics#RAID_LIFECYCLE_V1} 토픽으로 발행된다.
     * user-service notification consumer 가 본 type 을 수신하여
     * 참여자에게 {@code RAID_COMPLETED} 알림을 fan-out 한다.</p>
     */
    public static final String RAID_COMPLETED_V1 = "turtle.raid.completed.v1";

    /**
     * 레이드 취소 이벤트.
     *
     * <p>{@link TurtleTopics#RAID_LIFECYCLE_V1} 토픽으로 발행된다.
     * user-service notification consumer 가 본 type 을 수신하여
     * 참여자에게 {@code RAID_CANCELLED} 알림을 fan-out 한다.</p>
     */
    public static final String RAID_CANCELLED_V1 = "turtle.raid.cancelled.v1";

    /**
     * 레이드 참여 신청 이벤트.
     */
    public static final String PARTICIPATION_APPLIED_V1 = "turtle.participation.applied.v1";

    /**
     * 레이드 참여 인증 이벤트.
     *
     * <p>{@link TurtleTopics#PARTICIPATION_VERIFIED_V1} 토픽으로 발행된다.</p>
     */
    public static final String PARTICIPATION_VERIFIED_V1 = "turtle.participation.verified.v1";

    /**
     * 레이드 참여 완료 이벤트.
     */
    public static final String PARTICIPATION_COMPLETED_V1 = "turtle.participation.completed.v1";

    /**
     * 배지 수여 이벤트.
     */
    public static final String BADGE_AWARDED_V1 = "turtle.badge.awarded.v1";

    /**
     * 사진 confirm 완료 이벤트.
     *
     * <p>{@link TurtleTopics#PHOTO_UPLOADED_V1} 토픽으로 발행된다.
     * user-service notification consumer 가 본 type 을 수신하여
     * 업로더에게 {@code PHOTO_CONFIRMED} 알림을 발송한다.</p>
     */
    public static final String PHOTO_CONFIRMED_V1 = "turtle.photo.confirmed.v1";

    /**
     * 사진 soft delete 이벤트.
     *
     * <p>{@link TurtleTopics#PHOTO_DELETED_V1} 토픽으로 발행된다.</p>
     */
    public static final String PHOTO_DELETED_V1 = "turtle.photo.deleted.v1";

    /**
     * 사진 object storage 삭제 요청 이벤트.
     *
     * <p>{@link TurtleTopics#PHOTO_STORAGE_DELETE_REQUESTED_V1} 토픽으로 발행된다.</p>
     */
    public static final String PHOTO_STORAGE_DELETE_REQUESTED_V1 = "turtle.photo.storage-delete-requested.v1";

    /**
     * 알림 수신 설정 변경 projection 이벤트.
     *
     * <p>{@link TurtleTopics#NOTIFICATION_PREFERENCE_UPDATED_V1} 토픽으로 발행된다.
     * full snapshot 패턴 — consumer 가 part-update 처리 불필요.</p>
     */
    public static final String NOTIFICATION_PREFERENCE_UPDATED_V1 = "turtle.user.notification-preference.updated.v1";

    /**
     * 쓰레기 감지 이벤트.
     *
     * <p>{@link TurtleTopics#TRASH_DETECTED_V1} 토픽으로 발행된다.
     * producer: mqtt-bridge-service (MQTT {@code eco-turtle/robots/+/events} 구독,
     * envelope {@code type=trash_detected} 분기 → Kafka bridge).
     * consumer: robot-collection-service (감지 이력 누적 및 누적 통계 산출).</p>
     */
    public static final String TRASH_DETECTED_V1 = "turtle.trash.detected.v1";

    /**
     * 쓰레기 감지 기록 이벤트 (백엔드 내부 이벤트).
     *
     * <p>{@link TurtleTopics#TRASH_DETECTION_RECORDED_V1} 토픽으로 발행된다.
     * producer: robot-collection-service (TrashDetection PG 저장 완료 후 afterCommit 발행).
     * consumer: engagement-service (cumulative 통계 갱신 등 후속 처리).</p>
     *
     * <p>skip 정책: raidId null (fail-closed) 또는 detectionStatus=LOST 인 row 는 발행 대상에서 제외된다.</p>
     */
    public static final String TRASH_DETECTION_RECORDED_V1 = "turtle.trash.detection.recorded.v1";

    /**
     * 게스트 자격 흡수 이벤트.
     *
     * <p>{@link TurtleTopics#USER_GUEST_CLAIMED_V1} 토픽으로 발행된다.
     * producer: user-service ({@code UserClaimService}).
     * consumer: engagement-service, robot-collection-service (활동 소유권 마이그레이션).</p>
     */
    public static final String USER_GUEST_CLAIMED_V1 = "turtle.user.guest.claimed.v1";
}
