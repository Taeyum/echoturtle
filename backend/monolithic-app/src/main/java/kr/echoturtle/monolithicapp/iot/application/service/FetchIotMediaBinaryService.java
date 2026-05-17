package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.iot.application.port.in.FetchIotMediaBinaryUseCase;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

/**
 * {@link FetchIotMediaBinaryUseCase} 구현.
 *
 * <p>버킷 비공개를 유지한 채 백엔드 자격증명으로 GetObject 후 binary 스트림 relay.
 * objectKey 는 반드시 {@code iot/} prefix 로 시작해야 한다 — 다른 도메인(채팅 사진 등) 객체
 * 무단 조회 차단. 경로 traversal({@code ..}) 도 거부.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FetchIotMediaBinaryService implements FetchIotMediaBinaryUseCase {

    private static final String ALLOWED_KEY_PREFIX = "iot/";

    private final S3Client s3Client;
    private final S3Properties s3Properties;

    @Override
    public IotMediaBinary fetch(final String objectKey) {
        validate(objectKey);

        final GetObjectRequest request = GetObjectRequest.builder()
                .bucket(this.s3Properties.bucket())
                .key(objectKey)
                .build();

        try {
            final ResponseInputStream<GetObjectResponse> responseStream = this.s3Client.getObject(request);
            final String contentType = resolveContentType(objectKey, responseStream.response().contentType());
            final String etag = responseStream.response().eTag();

            log.debug("iot.media.binary fetched objectKey={} contentType={}", objectKey, contentType);
            return new IotMediaBinary(responseStream, contentType, etag);
        } catch (final NoSuchKeyException ex) {
            log.warn("iot.media.binary not_found objectKey={}", objectKey);
            throw new BusinessException(IotErrorCode.IOT_MEDIA_OBJECT_NOT_FOUND, ex);
        } catch (final SdkException ex) {
            log.warn("iot.media.binary storage_unavailable objectKey={} message={}", objectKey, ex.getMessage());
            throw new BusinessException(IotErrorCode.IOT_MEDIA_STORAGE_UNAVAILABLE, ex);
        }
    }

    private static void validate(final String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new BusinessException(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID, "objectKey 가 비어있습니다");
        }
        if (!objectKey.startsWith(ALLOWED_KEY_PREFIX)) {
            throw new BusinessException(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID,
                    "허용되지 않는 prefix — 입력=" + objectKey);
        }
        if (objectKey.contains("..") || objectKey.contains("//")) {
            throw new BusinessException(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID,
                    "경로 traversal 의심 — 입력=" + objectKey);
        }
    }

    private static String resolveContentType(final String objectKey, final String responseContentType) {
        if (responseContentType != null && !responseContentType.isBlank()) {
            return responseContentType;
        }
        final String lower = objectKey.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        return "application/octet-stream";
    }
}
