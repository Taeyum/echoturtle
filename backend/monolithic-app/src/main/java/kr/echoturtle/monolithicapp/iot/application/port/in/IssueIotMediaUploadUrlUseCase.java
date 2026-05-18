package kr.echoturtle.monolithicapp.iot.application.port.in;

/**
 * IoT 디바이스가 S3 에 사진/미디어를 직접 PUT 할 수 있는 presigned URL 을 발급하는 인바운드 포트.
 *
 * <p>실 업로드 트래픽은 디바이스 → S3 로 직접 흐르며, 백엔드는 권한 부여(URL 서명) 만 수행한다.
 * 업로드 완료 후 디바이스는 MQTT envelope 의 {@code data.image_url} 에 응답의 {@code imageUrl} 을
 * 넣어 publish 한다.</p>
 *
 * @since 2026-05
 */
public interface IssueIotMediaUploadUrlUseCase {

    /**
     * 지정된 로봇 ID + Content-Type 에 대한 presigned PUT URL 을 발급한다.
     *
     * <p>object key 는 {@code iot/trash/{robotId}/{uuidv7}.{ext}} 형태로 서버가 생성한다.
     * 클라이언트가 임의 키를 지정하지 못하게 막아 prefix 일관성과 보안을 유지한다.</p>
     *
     * @param command 발급 요청 — 로봇 ID + MIME type
     * @return upload URL (PUT 대상) + public 접근 URL (envelope 에 박을 값) + objectKey + 유효기간
     * @since 2026-05
     */
    IssueIotMediaUploadUrlResult issue(IssueIotMediaUploadUrlCommand command);

    /**
     * 발급 요청 입력값.
     *
     * @param robotId     로봇 식별자 (예: {@code turtle_small_001}) — 객체 키 prefix 에 포함됨
     * @param contentType MIME type (예: {@code image/jpeg})
     */
    record IssueIotMediaUploadUrlCommand(String robotId, String contentType) {}

    /**
     * 발급 결과.
     *
     * @param uploadUrl  디바이스가 PUT 요청을 보낼 presigned URL (TTL 지나면 무효)
     * @param imageUrl   업로드 완료 후 영구 접근 가능한 public URL — 디바이스가 MQTT envelope 의 image_url 에 채울 값
     * @param objectKey  S3 객체 키 (디버깅/감사용)
     * @param expiresIn  uploadUrl 의 유효 기간 (초)
     */
    record IssueIotMediaUploadUrlResult(String uploadUrl, String imageUrl, String objectKey, long expiresIn) {}
}
