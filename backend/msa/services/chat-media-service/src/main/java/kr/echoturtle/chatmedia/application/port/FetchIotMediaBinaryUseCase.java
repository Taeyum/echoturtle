package kr.echoturtle.chatmedia.application.port;

import java.io.InputStream;

/**
 * IoT 미디어 binary 스트림 조회 인바운드 포트.
 *
 * <p>S3 를 비공개로 유지한 채 백엔드가 자기 자격증명으로 객체를 받아 클라이언트에 relay 한다.
 * IoT trash_detection 이미지는 공개 데이터이므로 권한 검증 없이 누구나 GET 가능하다.</p>
 *
 * @since 2026-05
 */
public interface FetchIotMediaBinaryUseCase {

    /**
     * 지정된 objectKey 의 S3 객체 binary 스트림을 반환한다.
     *
     * <p>objectKey 는 반드시 {@code iot/} prefix 로 시작해야 한다.
     * 스트림 소비자는 사용 후 반드시 {@code close()} 를 호출해야 한다 (try-with-resources 권장).</p>
     *
     * @param objectKey S3 객체 키 (반드시 {@code iot/} prefix 시작)
     * @return binary 스트림 + Content-Type + ETag
     * @since 2026-05
     */
    IotMediaBinary fetch(String objectKey);

    /**
     * binary 스트림 조회 결과.
     *
     * @param stream      S3 응답 InputStream (호출자가 close 책임)
     * @param contentType MIME 타입 (S3 객체 메타데이터)
     * @param etag        S3 가 발급한 ETag
     */
    record IotMediaBinary(InputStream stream, String contentType, String etag) {
    }
}
