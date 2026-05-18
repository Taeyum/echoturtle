package kr.echoturtle.engagement.domain;

/**
 * 활동 로그 유형을 나타내는 열거형.
 *
 * <p>각 유형은 {@link ActivityLog#getPayload()} 의 JSON 구조 형식을 결정한다.</p>
 *
 * @since 2026-05-17
 */
public enum ActivityLogType {

    /** 레이드 참여 신청 완료 활동. */
    RAID_JOINED,

    /** 레이드 참여 인증(QR 스캔) 완료 활동. */
    RAID_VERIFIED,

    /** 레이드 참여 완료(보상 수령) 활동. */
    RAID_COMPLETED,

    /** 뱃지 획득 활동. */
    BADGE_EARNED
}
