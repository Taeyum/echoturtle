package kr.echoturtle.chatmedia.domain;

/**
 * 사진 공개 범위를 정의한다.
 *
 * <p>PUBLIC은 누구나 조회 가능하며, RAID_ONLY는 해당 레이드 참여자만 조회할 수 있다.</p>
 *
 * @since 2026-05-12
 */
public enum PhotoVisibility {

    /** 전체 공개. */
    PUBLIC,

    /** 레이드 참여자 한정 공개. */
    RAID_ONLY
}
