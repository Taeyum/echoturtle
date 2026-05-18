package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.port.FetchIotMediaBinaryUseCase;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort.BinaryStream;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.util.Objects;

/**
 * {@link FetchIotMediaBinaryUseCase} 구현.
 *
 * <p>버킷 비공개를 유지한 채 {@link PhotoStoragePort#getBinary} 를 통해 S3 객체를 relay 한다.
 * objectKey 는 반드시 {@code iot/} prefix 로 시작해야 하며, 경로 traversal({@code ..}) 도 거부한다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FetchIotMediaBinaryService implements FetchIotMediaBinaryUseCase {

    private static final String ALLOWED_KEY_PREFIX = "iot/";

    private final PhotoStoragePort photoStoragePort;

    /**
     * objectKey 유효성 검증 후 S3 binary 스트림을 반환한다.
     *
     * @param objectKey S3 객체 키
     * @return binary 스트림 + contentType + etag
     * @throws BusinessException objectKey 검증 실패 ({@link ChatMediaErrorCode#IOT_MEDIA_OBJECT_KEY_INVALID}),
     *                           객체 없음 ({@link ChatMediaErrorCode#IOT_MEDIA_OBJECT_NOT_FOUND}),
     *                           S3 호출 실패 ({@link ChatMediaErrorCode#IOT_MEDIA_STORAGE_UNAVAILABLE})
     * @since 2026-05
     */
    @Override
    public IotMediaBinary fetch(final String objectKey) {
        validate(objectKey);

        try {
            final BinaryStream stream = this.photoStoragePort.getBinary(objectKey);
            log.debug("iot.media.binary fetched objectKey={} contentType={}", objectKey, stream.contentType());
            return new IotMediaBinary(stream.stream(), stream.contentType(), stream.etag());

        } catch (final BusinessException ex) {
            // PhotoStoragePort 가 발행한 PHOTO_NOT_FOUND → IOT 도메인 코드로 변환
            if (ex.getErrorCode() == ChatMediaErrorCode.PHOTO_NOT_FOUND) {
                log.warn("iot.media.binary not_found objectKey={}", objectKey);
                throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_OBJECT_NOT_FOUND, ex);
            }
            if (ex.getErrorCode() == ChatMediaErrorCode.PHOTO_STORAGE_UNAVAILABLE) {
                log.warn("iot.media.binary storage_unavailable objectKey={}", objectKey);
                throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_STORAGE_UNAVAILABLE, ex);
            }
            throw ex;
        }
    }

    private static void validate(final String objectKey) {
        Objects.requireNonNull(objectKey, "objectKey 는 필수입니다");
        if (objectKey.isBlank()) {
            throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID, "objectKey 가 비어있습니다");
        }
        if (!objectKey.startsWith(ALLOWED_KEY_PREFIX)) {
            throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID,
                    "허용되지 않는 prefix — 입력=" + objectKey);
        }
        if (objectKey.contains("..") || objectKey.contains("//")) {
            throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID,
                    "경로 traversal 의심 — 입력=" + objectKey);
        }
    }
}
