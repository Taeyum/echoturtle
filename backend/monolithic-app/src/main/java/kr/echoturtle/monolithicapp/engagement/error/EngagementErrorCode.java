package kr.echoturtle.monolithicapp.engagement.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Engagement 도메인 에러 코드 정의 — ENG_001 ~ ENG_099 (레이드/참여 공통).
 *
 * @since 2026-04-23
 */
public enum EngagementErrorCode implements ErrorCode {

    /** 레이드를 찾을 수 없음. */
    RAID_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_001", "레이드를 찾을 수 없습니다"),

    /** 레이드 상태 전이 불가 (현재 상태에서 해당 전이를 허용하지 않음). */
    INVALID_RAID_STATE(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_002", "현재 상태에서 허용되지 않는 작업입니다"),

    /** 권한 없음 — 생성자 본인이 아님. */
    FORBIDDEN(HttpStatus.FORBIDDEN, "ENG_003", "해당 레이드에 대한 권한이 없습니다"),

    // ENG_004 결번 (미사용)
    // ENG_005 결번 (미사용)

    /** 참여를 찾을 수 없음. */
    PARTICIPATION_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_006", "참여 정보를 찾을 수 없습니다"),

    /** QR 토큰 재사용 시도. */
    QR_TOKEN_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_007", "이미 사용된 QR 토큰입니다"),

    // ENG_008 결번 (미사용)
    // ENG_009 결번 (미사용)

    /** 이미 완료된 참여는 취소 불가 — COMPLETED 상태에서 cancel() 호출 시. */
    PARTICIPATION_ALREADY_COMPLETED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_010", "이미 완료된 참여는 취소할 수 없습니다"),

    /** 인증 정보 없음 — 로그인이 필요한 엔드포인트. */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "ENG_011", "인증이 필요합니다"),

    /** 중복 참여 — UNIQUE(raid_id, user_id) 위반. */
    DUPLICATE_PARTICIPATION(HttpStatus.CONFLICT, "ENG_PART_001", "이미 참여한 레이드입니다"),

    /** 정원 초과. */
    CAPACITY_EXCEEDED(HttpStatus.CONFLICT, "ENG_PART_002", "레이드 정원이 초과되었습니다"),

    /** 참여 불가 상태의 레이드 (SCHEDULED/ACTIVE 아님). */
    RAID_NOT_OPEN(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_PART_003", "참여 신청이 불가능한 레이드 상태입니다"),

    /** 참여 신청 시 사용자를 찾을 수 없음. */
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_PART_004", "참여자 정보를 찾을 수 없습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    EngagementErrorCode(final HttpStatus httpStatus, final String code, final String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return this.httpStatus;
    }

    @Override
    public String code() {
        return this.code;
    }

    @Override
    public String message() {
        return this.message;
    }
}
