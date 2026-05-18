package kr.echoturtle.chatmedia.error;

import kr.echoturtle.common.web.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * chat-media-service 도메인 에러 코드를 정의한다.
 *
 * <p>CHAT_001~006: 채팅 메시지 오류 / CHAT_007~019: 사진·미디어 오류.</p>
 *
 * @since 2026-05-12
 */
public enum ChatMediaErrorCode implements ErrorCode {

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

    /** 조회 대상 사진 없음. */
    PHOTO_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT_012", "사진을 찾을 수 없습니다"),

    /** 레이드 비참여자가 RAID_ONLY 사진 접근 시도. */
    PHOTO_NOT_PARTICIPANT(HttpStatus.FORBIDDEN, "CHAT_013", "레이드 참여자만 접근할 수 있는 사진입니다"),

    /** confirm 요청의 photoId 와 objectKey 가 일치하지 않음. */
    PHOTO_ID_MISMATCH(HttpStatus.BAD_REQUEST, "CHAT_014", "사진 ID와 객체 키가 일치하지 않습니다"),

    /** 대기 또는 진행 중이 아닌 레이드의 채팅 전송 비허용. */
    CHAT_RAID_NOT_ACTIVE(HttpStatus.CONFLICT, "CHAT_015", "대기 또는 진행 중인 레이드에서만 채팅을 보낼 수 있습니다"),

    /** 사진 삭제 권한 없음. */
    PHOTO_DELETE_FORBIDDEN(HttpStatus.FORBIDDEN, "CHAT_016", "사진을 삭제할 권한이 없습니다"),

    /** 사진 저장소 접근 실패. */
    PHOTO_STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "CHAT_017", "사진 저장소에 접근할 수 없습니다"),

    /**
     * 이미 confirm 된 사진에 다른 trashType 으로 재확정 시도.
     *
     * <p>같은 trashType 으로의 재확정은 멱등 처리되며 이 에러를 발생시키지 않는다.
     * 다른 trashType 으로의 재확정은 의미론적 충돌로 간주하여 409 응답을 반환한다.</p>
     *
     * @since 2026-05-12
     */
    PHOTO_CONFIRM_TRASH_TYPE_CONFLICT(HttpStatus.CONFLICT, "CHAT_018",
            "이미 다른 종류로 확정된 사진입니다. 쓰레기 종류를 변경할 수 없습니다"),

    /** 사진 권한 정보를 확인할 수 없음. */
    PHOTO_PERMISSION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "CHAT_019",
            "사진 권한 정보를 일시적으로 확인할 수 없습니다"),

    /** IoT 미디어 업로드 URL 요청의 robotId/Content-Type 등 입력 검증 실패. */
    IOT_MEDIA_REQUEST_INVALID(HttpStatus.BAD_REQUEST, "CHAT_020", "유효하지 않은 IoT 미디어 요청입니다"),

    /** IoT 미디어 업로드 요청의 contentType 이 허용 목록(image/jpeg, image/png, image/webp) 외. */
    IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED(HttpStatus.BAD_REQUEST, "CHAT_021", "지원하지 않는 contentType 입니다"),

    /** binary relay 요청의 objectKey 가 허용 prefix(iot/) 가 아니거나 traversal 의심. */
    IOT_MEDIA_OBJECT_KEY_INVALID(HttpStatus.BAD_REQUEST, "CHAT_022", "유효하지 않은 objectKey 입니다"),

    /** binary relay 요청한 S3 객체가 존재하지 않음. */
    IOT_MEDIA_OBJECT_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT_023", "요청한 IoT 미디어를 찾을 수 없습니다"),

    /** binary relay 중 S3 SDK 호출 실패. */
    IOT_MEDIA_STORAGE_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "CHAT_024", "IoT 미디어 저장소를 일시적으로 사용할 수 없습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    ChatMediaErrorCode(final HttpStatus httpStatus, final String code, final String message) {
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
