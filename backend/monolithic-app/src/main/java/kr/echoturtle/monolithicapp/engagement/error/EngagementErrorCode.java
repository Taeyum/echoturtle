package kr.echoturtle.monolithicapp.engagement.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Engagement domain error codes.
 *
 * @since 2026-04-23
 */
public enum EngagementErrorCode implements ErrorCode {

    RAID_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_001", "레이드를 찾을 수 없습니다"),
    INVALID_RAID_STATE(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_002", "현재 상태에서 허용되지 않는 작업입니다"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "ENG_003", "해당 레이드에 대한 권한이 없습니다"),

    PARTICIPATION_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_006", "참여 정보를 찾을 수 없습니다"),
    QR_TOKEN_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_007", "이미 사용된 QR 토큰입니다"),
    INVALID_QR_TOKEN(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_008", "유효하지 않은 QR 토큰입니다"),
    RAID_NOT_ACTIVE_FOR_QR(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_009", "현재 QR 인증이 가능한 클린업이 아닙니다"),
    PARTICIPATION_ALREADY_COMPLETED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_010", "이미 완료된 참여는 취소할 수 없습니다"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "ENG_011", "인증이 필요합니다"),
    PARTICIPATION_ALREADY_VERIFIED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_012", "이미 참여 인증이 완료되었습니다"),
    ACTIVATION_NOT_READY(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_013", "클린업 시작은 예정 시각 30분 전부터 가능합니다"),
    CANCELLATION_DEADLINE_PASSED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_014", "시작 3시간 전까지만 취소할 수 있습니다"),
    RAID_EXPIRED(HttpStatus.GONE, "ENG_015", "만료된 레이드입니다"),
    HOST_QR_RELOAD_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_016", "호스트 QR 재발급이 필요합니다"),

    DUPLICATE_PARTICIPATION(HttpStatus.CONFLICT, "ENG_PART_001", "이미 참여한 레이드입니다"),
    CAPACITY_EXCEEDED(HttpStatus.CONFLICT, "ENG_PART_002", "레이드 정원이 초과되었습니다"),
    RAID_NOT_OPEN(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_PART_003", "참여 신청이 불가능한 레이드 상태입니다"),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_PART_004", "참여자 정보를 찾을 수 없습니다"),
    PARTICIPATION_ALREADY_COMPLETED_FOR_REAPPLY(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "ENG_PART_005",
            "완료된 참여는 다시 신청할 수 없습니다");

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
