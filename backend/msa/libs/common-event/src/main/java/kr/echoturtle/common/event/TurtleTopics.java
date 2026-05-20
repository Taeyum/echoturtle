package kr.echoturtle.common.event;

/**
 * Kafka topic 이름 상수 (broker destination).
 *
 * <p>모든 서비스는 topic 이름을 하드코딩하지 않고 이 클래스의 상수를 참조해야 한다.
 * topic 이름 변경 시 이 클래스만 수정하면 전체 서비스에 일괄 적용된다.</p>
 *
 * <p>본 클래스는 {@code registry.yaml}의 {@code kafka_topics} 를 상수화한 SSoT 이다.
 * 모든 상수는 {@code turtle.{domain}.{action}.v{version}} 패턴을 따른다.</p>
 *
 * <p><b>Kafka topic vs CloudEvents type</b>: 이 클래스의 상수는 Kafka broker destination 이다.
 * CloudEvents type 은 이와 별도이며 {@link CloudEventEnvelope#type()} 필드 또는
 * {@link TurtleEventTypes} 상수를 참조한다.
 * {@code registry.yaml} 이 두 개념을 분리 정의하며 이 클래스는 {@code kafka_topics} 섹션만 다룬다.</p>
 *
 * @since 2026-05-10
 */
public final class TurtleTopics {

    private TurtleTopics() {
        // 유틸리티 클래스 — 인스턴스 생성 금지
    }

    /**
     * 사용자 생애주기 이벤트 토픽.
     *
     * <p>회원가입, 탈퇴, 계정 복원 등 사용자 상태 전환 이벤트를 전달한다.</p>
     */
    public static final String USER_LIFECYCLE_V1 = "turtle.user-lifecycle.v1";

    /**
     * 채팅 메시지 발송 이벤트 토픽.
     */
    public static final String MESSAGE_SENT_V1 = "turtle.message.sent.v1";

    /**
     * 사진 업로드 이벤트 토픽.
     */
    public static final String PHOTO_UPLOADED_V1 = "turtle.photo.uploaded.v1";

    /**
     * 사진 soft delete 이벤트 토픽.
     */
    public static final String PHOTO_DELETED_V1 = "turtle.photo.deleted.v1";

    /**
     * 사진 object storage 삭제 요청 이벤트 토픽.
     */
    public static final String PHOTO_STORAGE_DELETE_REQUESTED_V1 = "turtle.photo.storage-delete-requested.v1";

    /**
     * 레이드 참여 인증 이벤트 토픽.
     */
    public static final String PARTICIPATION_VERIFIED_V1 = "turtle.participation.verified.v1";

    /**
     * 레이드 생애주기 이벤트 토픽 (생성, 시작, 완료, 취소).
     */
    public static final String RAID_LIFECYCLE_V1 = "turtle.raid.lifecycle.v1";

    /**
     * 쓰레기 수거 기록 이벤트 토픽.
     */
    public static final String COLLECTION_RECORDED_V1 = "turtle.collection.recorded.v1";

    /**
     * 알림 생성 이벤트 토픽.
     */
    public static final String NOTIFICATION_CREATED_V1 = "turtle.notification.created.v1";

    /**
     * 알림 수신 설정 변경 projection 토픽.
     *
     * <p>user-service 가 {@code NotificationPreference} 변경 시 발행한다.
     * notification-service 가 full snapshot 으로 소비하여 fanout 직전
     * {@code webPushEnabled} 등을 확인하는 read-model 을 유지한다.</p>
     */
    public static final String NOTIFICATION_PREFERENCE_UPDATED_V1 = "turtle.user.notification-preference.updated.v1";

    /**
     * 쓰레기 감지 이벤트 토픽 (로봇 → 백엔드).
     *
     * <p>producer: mqtt-bridge-service (MQTT {@code eco-turtle/robots/+/events} 구독,
     * envelope {@code type=trash_detected} 분기 → Kafka bridge).
     * consumer: robot-collection-service (감지 이력 누적 및 누적 통계 산출).
     * CloudEvents type: {@link TurtleEventTypes#TRASH_DETECTED_V1}.</p>
     */
    public static final String TRASH_DETECTED_V1 = "turtle.trash.detected.v1";

    /**
     * 쓰레기 감지 기록 이벤트 토픽 (백엔드 내부 이벤트).
     *
     * <p>producer: robot-collection-service (TrashDetection PG 저장 완료 후 afterCommit 발행).
     * consumer: engagement-service (cumulative 통계 갱신 등 후속 처리).
     * CloudEvents type: {@link TurtleEventTypes#TRASH_DETECTION_RECORDED_V1}.</p>
     *
     * <p>skip 정책: raidId null (fail-closed) 또는 detectionStatus=LOST 인 row 는 발행 대상에서 제외된다.
     * publisher 까지 도달한 페이로드의 raidId 는 non-null 이 보장된다.</p>
     */
    public static final String TRASH_DETECTION_RECORDED_V1 = "turtle.trash.detection.recorded.v1";

    /**
     * 로봇 상태 보고 이벤트 토픽.
     */
    public static final String ROBOT_STATUS_V1 = "turtle.robot.status.v1";

    /**
     * 게스트 자격 흡수 이벤트 토픽.
     *
     * <p>producer: user-service ({@code UserClaimService} — Outbox afterCommit 발행).
     * consumer: engagement-service, robot-collection-service (활동 소유권 마이그레이션).
     * CloudEvents type: {@link TurtleEventTypes#USER_GUEST_CLAIMED_V1}.</p>
     */
    public static final String USER_GUEST_CLAIMED_V1 = "turtle.user.guest.claimed.v1";
}
