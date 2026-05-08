package kr.echoturtle.monolithicapp.chatmedia.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 채팅/미디어 도메인 에러 코드 정의.
 *
 * <p>CHAT_001~005: 채팅 메시지 오류 / CHAT_006(GUEST_NOT_ALLOWED, 403) / CHAT_007~014: 사진·미디어 오류.</p>
 *
 * @since 2026-04-23
 */
public enum ChatErrorCode implements ErrorCode {

    /** 레이드를 찾을 수 없음 (raidId 존재하지 않음). */
    CHAT_RAID_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT_001", "존재하지 않는 레이드입니다"),

    /** 채팅 메시지 전송 권한 없음 (레이드 참여자가 아님). */
    CHAT_NOT_PARTICIPANT(HttpStatus.FORBIDDEN, "CHAT_002", "레이드 참여자만 메시지를 전송할 수 있습니다"),

    /** 메시지 길이 초과 (500자 제한). */
    CHAT_MESSAGE_TOO_LONG(HttpStatus.BAD_REQUEST, "CHAT_003", "메시지는 500자를 초과할 수 없습니다"),

    /** 빈 메시지 전송 시도. */
    CHAT_MESSAGE_EMPTY(HttpStatus.BAD_REQUEST, "CHAT_004", "메시지 내용을 입력해주세요"),

    /** 채팅 메시지를 찾을 수 없음. */
    CHAT_MESSAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT_005", "존재하지 않는 메시지입니다"),

    /** 게스트 사용자의 메시지 전송 비허용. */
    CHAT_GUEST_NOT_ALLOWED(HttpStatus.FORBIDDEN, "CHAT_006", "게스트 사용자는 메시지를 전송할 수 없습니다"),

    /** 대기 또는 진행 중이 아닌 레이드의 채팅 전송 비허용. */
    CHAT_RAID_NOT_ACTIVE(HttpStatus.CONFLICT, "CHAT_015", "대기 또는 진행 중인 레이드에서만 채팅을 보낼 수 있습니다"),

    /** 사진 업로드 실패. */
    PHOTO_UPLOAD_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "CHAT_007", "사진 업로드 중 오류가 발생했습니다"),

    /** 확정 대상 사진을 찾을 수 없음. */
    PHOTO_CONFIRM_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT_008", "확정할 사진을 찾을 수 없습니다"),

    /** 사진 공개 범위 접근 권한 없음. */
    PHOTO_VISIBILITY_FORBIDDEN(HttpStatus.FORBIDDEN, "CHAT_009", "해당 사진에 접근할 권한이 없습니다"),

    /** 지원하지 않는 파일 형식. */
    PHOTO_UNSUPPORTED_TYPE(HttpStatus.BAD_REQUEST, "CHAT_010", "지원하지 않는 파일 형식입니다"),

    /** 파일 크기 초과. */
    PHOTO_FILE_TOO_LARGE(HttpStatus.BAD_REQUEST, "CHAT_011", "파일 크기가 허용 한도를 초과했습니다"),

    /** binary 스트림 조회 대상 사진 없음. */
    PHOTO_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT_012", "사진을 찾을 수 없습니다"),

    /** binary 스트림 조회 권한 없음 — 레이드 비참여자가 PARTICIPANTS_ONLY 사진 접근 시도. */
    PHOTO_NOT_PARTICIPANT(HttpStatus.FORBIDDEN, "CHAT_013", "레이드 참여자만 접근할 수 있는 사진입니다"),

    /** confirm 요청의 photoId와 objectKey 가 일치하지 않음. */
    PHOTO_ID_MISMATCH(HttpStatus.BAD_REQUEST, "CHAT_014", "사진 ID와 객체 키가 일치하지 않습니다"),

    /** 사진 삭제 권한 없음. */
    PHOTO_DELETE_FORBIDDEN(HttpStatus.FORBIDDEN, "CHAT_016", "사진을 삭제할 권한이 없습니다"),

    /** 사진 저장소 접근 실패. */
    PHOTO_STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "CHAT_017", "사진 저장소에 접근할 수 없습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    ChatErrorCode(final HttpStatus httpStatus, final String code, final String message) {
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
