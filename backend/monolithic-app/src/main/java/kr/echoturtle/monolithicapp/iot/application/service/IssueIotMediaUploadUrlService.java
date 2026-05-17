package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.crosscut.s3.S3PresignedUrlIssuer;
import kr.echoturtle.monolithicapp.crosscut.s3.S3PresignedUrlIssuer.PresignedUploadUrl;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueIotMediaUploadUrlUseCase;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

/**
 * {@link IssueIotMediaUploadUrlUseCase} 의 application-layer 구현.
 *
 * <p>객체 키는 {@code iot/trash/{robotId}/{uuidv7}.{ext}} 형태로 서버에서 생성한다.
 * 발급 후에는 DB 메타 저장 안 함 — 디바이스가 업로드 완료 후 MQTT envelope 의 image_url 로 보내고,
 * 그 envelope 이 {@code ReceiveTrashDetectionService} 등을 통해 정식 도메인 레코드(trash_detection.image_url) 가 된다.</p>
 *
 * <p>채팅 사진({@code PhotoPresignService}) 과 달리 IoT 는 사전 메타 저장 없이 fire-and-forget.
 * 업로드 실패/누락 시 trash_detection 에 image_url 만 빠짐 — 도메인 단계가 graceful 하게 처리.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Service
public class IssueIotMediaUploadUrlService implements IssueIotMediaUploadUrlUseCase {

    private static final Duration PRESIGN_TTL = Duration.ofMinutes(5);
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private final S3PresignedUrlIssuer s3PresignedUrlIssuer;
    private final S3Properties s3Properties;
    private final UuidV7Generator uuidV7Generator;
    private final String photoBaseUrl;

    public IssueIotMediaUploadUrlService(
            final S3PresignedUrlIssuer s3PresignedUrlIssuer,
            final S3Properties s3Properties,
            final UuidV7Generator uuidV7Generator,
            @Value("${app.photo.base-url}") final String photoBaseUrl
    ) {
        this.s3PresignedUrlIssuer = s3PresignedUrlIssuer;
        this.s3Properties = s3Properties;
        this.uuidV7Generator = uuidV7Generator;
        this.photoBaseUrl = photoBaseUrl;
    }

    @Override
    public IssueIotMediaUploadUrlResult issue(final IssueIotMediaUploadUrlCommand command) {
        Objects.requireNonNull(command, "command 는 필수입니다");
        Objects.requireNonNull(command.robotId(), "robotId 는 필수입니다");
        Objects.requireNonNull(command.contentType(), "contentType 는 필수입니다");

        if (command.robotId().isBlank()) {
            throw new BusinessException(IotErrorCode.IOT_MEDIA_REQUEST_INVALID, "robotId 가 비어있습니다");
        }
        if (!isSafeRobotId(command.robotId())) {
            throw new BusinessException(IotErrorCode.IOT_MEDIA_REQUEST_INVALID,
                    "robotId 는 [a-zA-Z0-9_-] 만 허용됩니다 — 입력=" + command.robotId());
        }
        if (!ALLOWED_CONTENT_TYPES.contains(command.contentType())) {
            throw new BusinessException(IotErrorCode.IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED,
                    "지원 contentType: " + ALLOWED_CONTENT_TYPES + ", 입력=" + command.contentType());
        }

        final String extension = resolveExtension(command.contentType());
        final String objectKey = "iot/trash/%s/%s.%s".formatted(
                command.robotId(),
                this.uuidV7Generator.next(),
                extension);

        final PresignedUploadUrl presigned = this.s3PresignedUrlIssuer.issueUploadUrl(
                objectKey, command.contentType(), PRESIGN_TTL);

        final String imageUrl = composeImageUrl(presigned.objectKey());

        log.debug("iot.media.presign issued robotId={} objectKey={} ttl={}s",
                command.robotId(), presigned.objectKey(), presigned.expiresIn());

        return new IssueIotMediaUploadUrlResult(
                presigned.uploadUrl(),
                imageUrl,
                presigned.objectKey(),
                presigned.expiresIn());
    }

    /**
     * objectKey 를 백엔드 binary relay 엔드포인트 URL 로 조립한다.
     *
     * <p>버킷이 비공개라 직접 S3 URL 은 외부에서 GET 불가. 대신 채팅 사진과 동일한
     * 백엔드 relay 패턴({@code /api/v1/iot/media/binary?key=...}) 으로 노출한다.
     * base URL 은 {@code app.photo.base-url} (env {@code APP_PHOTO_BASE_URL}) 재사용.</p>
     */
    private String composeImageUrl(final String objectKey) {
        final String base = this.photoBaseUrl == null ? "" : this.photoBaseUrl.replaceAll("/+$", "");
        final String encodedKey = URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
        return "%s/api/v1/iot/media/binary?key=%s".formatted(base, encodedKey);
    }

    private String resolveExtension(final String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw new BusinessException(IotErrorCode.IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED,
                    "unhandled contentType=" + contentType);
        };
    }

    private static boolean isSafeRobotId(final String robotId) {
        for (int i = 0; i < robotId.length(); i++) {
            final char c = robotId.charAt(i);
            final boolean ok =
                    (c >= 'a' && c <= 'z') ||
                    (c >= 'A' && c <= 'Z') ||
                    (c >= '0' && c <= '9') ||
                    c == '-' || c == '_';
            if (!ok) return false;
        }
        return true;
    }
}
