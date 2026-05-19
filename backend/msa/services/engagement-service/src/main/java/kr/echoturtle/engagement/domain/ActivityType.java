package kr.echoturtle.engagement.domain;

/**
 * 사용자 활동 유형 enum.
 *
 * <p>{@link ActivityLog#getActivityType()} 의 값으로 사용된다. monolithic
 * {@code ActivityType} 과 동일한 항목 집합을 유지하여 cross-system parity 를 보장한다.
 * DB 저장 시 {@link jakarta.persistence.EnumType#STRING} 으로 직렬화된다.</p>
 *
 * @since 2026-05-19
 */
public enum ActivityType {

    /** 레이드 참여 신청. */
    PARTICIPATION_APPLIED,

    /** QR 코드 인증 완료. */
    PARTICIPATION_VERIFIED,

    /** 레이드 완료 정산. */
    RAID_COMPLETED,

    /** 사진 업로드. */
    PHOTO_UPLOADED,

    /** 시민 클린업 주최 보너스 지급. */
    HOST_BONUS_AWARDED,

    /** 뱃지 수여. */
    BADGE_AWARDED,

    /** Optimistic Lock 재시도 한도 초과로 정산 실패. */
    RETRY_EXCEEDED
}
