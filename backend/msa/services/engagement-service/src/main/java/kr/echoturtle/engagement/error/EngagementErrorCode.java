package kr.echoturtle.engagement.error;

import kr.echoturtle.common.web.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * Engagement 도메인의 API 오류 코드를 정의한다.
 *
 * @since 2026-05-11
 */
public enum EngagementErrorCode implements ErrorCode {

    /** 레이드를 찾을 수 없는 경우를 나타낸다. */
    RAID_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_001", "레이드를 찾을 수 없습니다"),
    /** 레이드 상태 전이가 현재 상태에서 허용되지 않는 경우를 나타낸다. */
    INVALID_RAID_STATE(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_002", "현재 상태에서 허용되지 않는 작업입니다"),
    /** 인증된 사용자가 해당 레이드를 관리할 권한이 없는 경우를 나타낸다. */
    FORBIDDEN(HttpStatus.FORBIDDEN, "ENG_003", "해당 레이드에 대한 권한이 없습니다"),
    /** 요청 파라미터 값이 허용 범위를 벗어나거나 형식에 맞지 않는 경우를 나타낸다. */
    INVALID_PARAMETER(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_004", "요청 파라미터 값이 유효하지 않습니다"),

    /** 참여 상태 전이가 현재 상태에서 허용되지 않는 경우를 나타낸다. */
    INVALID_PARTICIPATION_STATE(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_005", "참여 상태 전이가 허용되지 않습니다"),
    /** 참여 정보를 찾을 수 없는 경우를 나타낸다. */
    PARTICIPATION_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_006", "참여 정보를 찾을 수 없습니다"),
    /** 이미 사용된 QR 토큰으로 인증을 시도한 경우를 나타낸다. */
    QR_TOKEN_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_007", "이미 사용된 QR 토큰입니다"),
    /** QR 토큰이 현재 활성 세션과 일치하지 않거나 만료된 경우를 나타낸다. */
    INVALID_QR_TOKEN(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_008", "유효하지 않은 QR 토큰입니다"),
    /** 레이드가 QR 인증을 받을 수 있는 ACTIVE 상태가 아닌 경우를 나타낸다. */
    RAID_NOT_ACTIVE_FOR_QR(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_009", "현재 QR 인증이 가능한 클린업이 아닙니다"),
    /** 인증이 필요한 요청에서 인증 정보가 없는 경우를 나타낸다. */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "ENG_011", "인증이 필요합니다"),
    /** 이미 인증된 참여를 다시 인증하려는 경우를 나타낸다. */
    PARTICIPATION_ALREADY_VERIFIED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_012", "이미 참여 인증이 완료되었습니다"),
    /** 레이드 활성화 가능 시간이 아직 도래하지 않은 경우를 나타낸다. */
    ACTIVATION_NOT_READY(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_013", "클린업 시작은 예정 시각 30분 전부터 가능합니다"),
    /** 참여 취소 가능 시간이 지난 경우를 나타낸다. */
    CANCELLATION_DEADLINE_PASSED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_014", "시작 3시간 전까지만 취소할 수 있습니다"),
    /** 종료 시간이 지난 레이드에 command/query 를 수행한 경우를 나타낸다. */
    RAID_EXPIRED(HttpStatus.GONE, "ENG_015", "만료된 레이드입니다"),
    /** 호스트가 raw QR 토큰을 다시 발급해야 하는 경우를 나타낸다. */
    HOST_QR_RELOAD_REQUIRED(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_016", "호스트 QR 재발급이 필요합니다"),
    /** ACTIVE 상태 레이드에 activation 을 재시도하는 등 허용되지 않는 상태 전이를 나타낸다. */
    INVALID_STATE_TRANSITION(HttpStatus.BAD_REQUEST, "ENG_017", "현재 상태에서 허용되지 않는 상태 전이입니다"),
    /** 취소 불가능한 상태의 레이드에 취소를 요청한 경우를 나타낸다. */
    INVALID_CANCELLATION_REQUEST(HttpStatus.BAD_REQUEST, "ENG_018", "현재 상태에서 취소할 수 없습니다"),
    /** 완료 불가능한 상태의 레이드에 완료를 요청한 경우를 나타낸다. */
    INVALID_COMPLETION_REQUEST(HttpStatus.BAD_REQUEST, "ENG_019", "현재 상태에서 완료할 수 없습니다"),
    /** 이미 활성 호스트 QR 세션이 존재하는 상태에서 신규 세션 발행을 요청한 경우를 나타낸다. */
    HOST_QR_SESSION_CONFLICT(HttpStatus.CONFLICT, "ENG_020", "이미 활성 호스트 QR 세션이 존재합니다"),
    /** 제출된 raw QR 토큰의 hash 가 DB 에 저장된 활성 QR hash 와 일치하지 않는 경우를 나타낸다. */
    QR_TOKEN_INVALID(HttpStatus.BAD_REQUEST, "ENG_021", "유효하지 않은 QR 토큰입니다"),
    /** 참여 소유자 또는 레이드 creator 가 아닌 사용자가 참여 정보에 접근하는 경우를 나타낸다. */
    PARTICIPATION_FORBIDDEN(HttpStatus.FORBIDDEN, "ENG_022", "참여 정보에 접근할 권한이 없습니다"),

    /** 동일 사용자가 같은 레이드에 중복 참여 신청한 경우를 나타낸다. */
    DUPLICATE_PARTICIPATION(HttpStatus.CONFLICT, "ENG_PART_001", "이미 참여한 레이드입니다"),
    /** 레이드 정원이 초과된 경우를 나타낸다. */
    CAPACITY_EXCEEDED(HttpStatus.CONFLICT, "ENG_PART_002", "레이드 정원이 초과되었습니다"),
    /** 현재 레이드 상태가 참여 신청을 허용하지 않는 경우를 나타낸다. */
    RAID_NOT_OPEN(HttpStatus.UNPROCESSABLE_ENTITY, "ENG_PART_003", "참여 신청이 불가능한 레이드 상태입니다"),
    /** 참여 신청 대상 사용자를 찾을 수 없는 경우를 나타낸다. */
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "ENG_PART_004", "참여자 정보를 찾을 수 없습니다"),
    /** 완료된 참여 이력으로 재신청을 시도한 경우를 나타낸다. */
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

    /**
     * {@inheritDoc}
     */
    @Override
    public HttpStatus status() {
        return this.httpStatus;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String code() {
        return this.code;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String message() {
        return this.message;
    }
}
