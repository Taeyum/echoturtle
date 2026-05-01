package kr.echoturtle.monolithicapp.engagement.domain;

/**
 * 사용자 활동 유형을 나타내는 열거형.
 *
 * <p>ActivityLog 엔티티의 {@code activity_type} 컬럼에 문자열로 저장된다.</p>
 *
 * @since 2026-04-23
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
