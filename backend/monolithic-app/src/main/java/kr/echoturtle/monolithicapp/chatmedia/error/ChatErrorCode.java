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

    /**
     * 사진 삭제 권한 없음.
     *
     * <p>이 코드는 2026-05-08 (MR !227) 부터 "사진 삭제 권한 없음" 의미로 사용한다.
     * 그 이전까지 {@code CHAT_016} 은 {@link #PHOTO_STORAGE_UNAVAILABLE} 의미로 사용되었다.</p>
     *
     * <p><b>외부 운영 영향</b>: 옛 의미(storage unavailable) 에 의존한 alert 룰/FE 메시지 매핑/QA 문서가 있다면
     * 2026-05-08 이후 수신한 응답의 {@code CHAT_016} 은 새 의미(delete forbidden) 으로 해석해야 한다.
     * 이전 의미를 검색하려면 {@link #PHOTO_STORAGE_UNAVAILABLE} ({@code CHAT_017}) 을 함께 조회한다.</p>
     *
     * @since 2026-05-08
     */
    PHOTO_DELETE_FORBIDDEN(HttpStatus.FORBIDDEN, "CHAT_016", "사진을 삭제할 권한이 없습니다"),

    /**
     * 사진 저장소 접근 실패.
     *
     * <p>이 코드는 2026-05-08 (MR !227) 부터 {@code CHAT_017} 로 이동되었다.
     * 그 이전까지 같은 의미가 {@code CHAT_016} 으로 응답되었다.</p>
     *
     * @since 2026-05-08
     */
    PHOTO_STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "CHAT_017", "사진 저장소에 접근할 수 없습니다"),

    /**
     * 업로드 파일의 MIME sniffing(magic number 검사) 결과가 화이트리스트 외이거나
     * 헤더의 declared Content-Type 과 본문 magic number 가 불일치 (spoofing 의심).
     *
     * <p>2026-05 Phase 8-B-2 (S3 → 로컬 디스크 전환) 으로 신설. 백엔드가 multipart/form-data 로
     * 직접 수신하는 패턴에서는 클라이언트가 보낸 {@code Content-Type} 헤더를 신뢰하지 않고
     * 본문 첫 12바이트의 magic number 로 실제 MIME 을 재판정한다.</p>
     *
     * @since 2026-05
     */
    PHOTO_MIME_INVALID(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "CHAT_018", "지원하지 않는 이미지 형식입니다"),

    /**
     * 디스크 IO 실패 — write 중 IOException 또는 multipart 본문 read 실패.
     *
     * <p>2026-05 Phase 8-B-2 (S3 → 로컬 디스크 전환) 으로 신설. 호스트 디스크 full / 퍼미션 등
     * 운영 환경 장애 시 발생한다.</p>
     *
     * @since 2026-05
     */
    PHOTO_STORE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "CHAT_019", "사진 저장에 실패했습니다"),

    /**
     * storage key 형식 오류 — path traversal 의심, 절대경로 / null byte 포함 등.
     *
     * <p>2026-05 Phase 8-B-2 (S3 → 로컬 디스크 전환) 으로 신설. binary relay 호출 시
     * DB 에 저장된 정상 key 가 아닌, 외부에서 조작된 key 가 들어왔을 때를 방어한다.</p>
     *
     * @since 2026-05
     */
    PHOTO_OBJECT_KEY_INVALID(HttpStatus.BAD_REQUEST, "CHAT_020", "유효하지 않은 사진 키입니다");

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
