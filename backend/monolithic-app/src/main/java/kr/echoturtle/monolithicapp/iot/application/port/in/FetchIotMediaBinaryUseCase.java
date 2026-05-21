package kr.echoturtle.monolithicapp.iot.application.port.in;

import java.io.InputStream;

/**
 * IoT 미디어 binary 스트림 조회 UseCase.
 *
 * <p>S3 를 비공개로 유지한 채 백엔드가 자기 자격증명으로 객체를 받아 클라이언트에 relay 한다.
 * 채팅 사진({@code PhotoBinaryService}) 과 동일한 패턴이며, IoT 는 권한 검증 없이 누구나 GET 가능
 * (도메인 단계의 trash_detection.image_url 이 어차피 공개 데이터).</p>
 *
 * @since 2026-05
 */
public interface FetchIotMediaBinaryUseCase {

    IotMediaBinary fetch(String objectKey);

    /** binary 스트림 + Content-Type. ETag 는 objectKey 자체에서 파생. */
    record IotMediaBinary(InputStream stream, String contentType, String etag) {}
}
