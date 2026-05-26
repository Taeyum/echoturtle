package kr.echoturtle.monolithicapp.iot.error;

import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * IoT 도메인 에러 코드 정의.
 *
 * <p>코드 체계: IOT_001 ~ IOT_099</p>
 *
 * @since 2026-05
 */
public enum IotErrorCode implements ErrorCode {

    /** MQTT topic 이 지원하지 않는 형식이거나 4-tier 계층 검증에 실패함. */
    MQTT_TOPIC_UNSUPPORTED(HttpStatus.BAD_REQUEST, "IOT_001", "지원하지 않는 MQTT topic 형식입니다"),

    /** MQTT payload 역직렬화 또는 bean validation 에 실패함. */
    MQTT_PAYLOAD_INVALID(HttpStatus.BAD_REQUEST, "IOT_002", "유효하지 않은 MQTT payload 입니다"),

    /** IoT 미디어 업로드 URL 요청의 robotId/Content-Type 등 입력 검증 실패. */
    IOT_MEDIA_REQUEST_INVALID(HttpStatus.BAD_REQUEST, "IOT_003", "유효하지 않은 IoT 미디어 요청입니다"),

    /** IoT 미디어 업로드 요청의 contentType 이 허용 목록(image/jpeg, image/png, image/webp) 외. */
    IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED(HttpStatus.BAD_REQUEST, "IOT_004", "지원하지 않는 contentType 입니다"),

    /** binary relay 요청의 objectKey 가 허용 prefix(iot/) 가 아니거나 traversal 의심. */
    IOT_MEDIA_OBJECT_KEY_INVALID(HttpStatus.BAD_REQUEST, "IOT_005", "유효하지 않은 objectKey 입니다"),

    /** binary relay 요청한 S3 객체가 존재하지 않음. */
    IOT_MEDIA_OBJECT_NOT_FOUND(HttpStatus.NOT_FOUND, "IOT_006", "요청한 IoT 미디어를 찾을 수 없습니다"),

    /** binary relay 중 S3 SDK 호출 실패. */
    IOT_MEDIA_STORAGE_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "IOT_007", "IoT 미디어 저장소를 일시적으로 사용할 수 없습니다"),

    /** 로봇 명령 요청 본문 검증 실패 (action 미지원, robotId 비어있음 등). */
    ROBOT_COMMAND_REQUEST_INVALID(HttpStatus.BAD_REQUEST, "IOT_008", "유효하지 않은 로봇 명령 요청입니다"),

    /** 로봇 명령의 envelope.data 가 action 별 필수 필드 누락. */
    ROBOT_COMMAND_REQUIRED_FIELD_MISSING(HttpStatus.BAD_REQUEST, "IOT_009", "필수 명령 필드가 누락됐습니다"),

    /** 로봇 명령 envelope JSON 직렬화 실패 (내부 오류). */
    ROBOT_COMMAND_SERIALIZE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "IOT_010", "로봇 명령 직렬화에 실패했습니다"),

    /** MQTT broker 로 명령 publish 실패 (broker 다운/네트워크 등). */
    ROBOT_COMMAND_PUBLISH_FAILED(HttpStatus.BAD_GATEWAY, "IOT_011", "로봇 명령 송신에 실패했습니다"),

    /** 업로드 파일이 max-file-size 를 초과함 (로컬 디스크 저장 패턴). */
    IOT_MEDIA_FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "IOT_012", "업로드 파일이 허용 크기를 초과합니다"),

    /** 업로드 파일의 MIME sniffing 결과가 화이트리스트 외 / 헤더 magic number 불일치. */
    IOT_MEDIA_MIME_INVALID(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IOT_013", "지원하지 않는 이미지 형식입니다"),

    /** 디스크 IO 실패 — write/read 중 IOException 발생. */
    IOT_MEDIA_STORE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "IOT_014", "IoT 미디어 저장에 실패했습니다");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    IotErrorCode(final HttpStatus httpStatus, final String code, final String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    /**
     * HTTP 상태 코드를 반환한다.
     *
     * @return HTTP 상태
     */
    @Override
    public HttpStatus status() {
        return this.httpStatus;
    }

    /**
     * 도메인 에러 코드 문자열을 반환한다.
     *
     * @return IOT_NNN 형식의 코드
     */
    @Override
    public String code() {
        return this.code;
    }

    /**
     * 사용자에게 노출 가능한 한글 메시지를 반환한다.
     *
     * @return 한글 메시지
     */
    @Override
    public String message() {
        return this.message;
    }
}
