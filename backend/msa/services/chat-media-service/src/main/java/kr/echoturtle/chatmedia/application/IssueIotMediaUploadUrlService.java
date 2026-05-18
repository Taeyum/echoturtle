package kr.echoturtle.chatmedia.application;

import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort;
import kr.echoturtle.chatmedia.application.port.PhotoStoragePort.PresignResult;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * {@link IssueIotMediaUploadUrlUseCase} 의 application-layer 구현.
 *
 * <p>객체 키는 {@code iot/trash/{robotId}/{uuidv7}.{ext}} 형태로 서버에서 생성한다.
 * 발급 후 DB 메타 저장 없이 fire-and-forget — 디바이스가 업로드 완료 후 MQTT envelope 의
 * image_url 로 전달하면 MQTT handler 가 도메인 레코드를 생성한다.</p>
 *
 * <p>채팅 사진({@code PhotoService}) 과 달리 IoT 는 사전 메타 저장 없이 presign 만 수행한다.
 * 업로드 실패/누락 시 trash_detection 에 image_url 이 빠지며 도메인 단계에서 graceful 하게 처리된다.</p>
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
    private static final String IOT_KEY_PREFIX = "iot/trash/";

    private final PhotoStoragePort photoStoragePort;
    private final UuidV7Generator uuidV7Generator;
    private final String photoBaseUrl;

    /**
     * 생성자 주입.
     *
     * @param photoStoragePort S3 presign 어댑터
     * @param uuidV7Generator  UUIDv7 발급기
     * @param photoBaseUrl     binary relay URL 의 base (예: {@code https://api.echoturtle.kr})
     */
    public IssueIotMediaUploadUrlService(
            final PhotoStoragePort photoStoragePort,
            final UuidV7Generator uuidV7Generator,
            @Value("${app.photo.base-url}") final String photoBaseUrl
    ) {
        this.photoStoragePort = photoStoragePort;
        this.uuidV7Generator = uuidV7Generator;
        this.photoBaseUrl = photoBaseUrl;
    }

    /**
     * presigned PUT URL 과 binary relay URL 을 발급한다.
     *
     * @param command robotId + contentType
     * @return uploadUrl + imageUrl + objectKey + expiresIn
     * @throws BusinessException robotId 형식 위반 ({@link ChatMediaErrorCode#IOT_MEDIA_REQUEST_INVALID}),
     *                           미지원 contentType ({@link ChatMediaErrorCode#IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED})
     * @since 2026-05
     */
    @Override
    public IssueIotMediaUploadUrlResult issue(final IssueIotMediaUploadUrlCommand command) {
        Objects.requireNonNull(command, "command 는 필수입니다");
        Objects.requireNonNull(command.robotId(), "robotId 는 필수입니다");
        Objects.requireNonNull(command.contentType(), "contentType 는 필수입니다");

        if (command.robotId().isBlank()) {
            throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_REQUEST_INVALID, "robotId 가 비어있습니다");
        }
        if (!isSafeRobotId(command.robotId())) {
            throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_REQUEST_INVALID,
                    "robotId 는 [a-zA-Z0-9_-] 만 허용됩니다 — 입력=" + command.robotId());
        }
        if (!ALLOWED_CONTENT_TYPES.contains(command.contentType())) {
            throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED,
                    "지원 contentType: " + ALLOWED_CONTENT_TYPES + ", 입력=" + command.contentType());
        }

        final String extension = resolveExtension(command.contentType());
        final String objectKey = IOT_KEY_PREFIX + command.robotId() + "/" +
                this.uuidV7Generator.next() + "." + extension;

        final PresignResult presignResult = this.photoStoragePort.presignPut(objectKey, command.contentType());
        final long expiresInSeconds = computeExpiresIn(presignResult.expiration());
        final String imageUrl = composeImageUrl(objectKey);

        log.debug("iot.media.presign issued robotId={} objectKey={} ttl={}s",
                command.robotId(), objectKey, expiresInSeconds);

        return new IssueIotMediaUploadUrlResult(
                presignResult.uploadUrl(),
                imageUrl,
                objectKey,
                expiresInSeconds);
    }

    /**
     * objectKey 를 백엔드 binary relay 엔드포인트 URL 로 조립한다.
     *
     * <p>버킷이 비공개라 직접 S3 URL 은 외부에서 GET 불가. 대신 채팅 사진과 동일한
     * binary relay 패턴({@code /api/v1/iot/media/binary?key=...}) 으로 노출한다.</p>
     *
     * @param objectKey S3 객체 키
     * @return binary relay URL
     */
    private String composeImageUrl(final String objectKey) {
        final String base = this.photoBaseUrl == null ? "" : this.photoBaseUrl.replaceAll("/+$", "");
        final String encodedKey = URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
        return base + "/api/v1/iot/media/binary?key=" + encodedKey;
    }

    private static long computeExpiresIn(final Instant expiration) {
        final long seconds = Duration.between(Instant.now(), expiration).getSeconds();
        return Math.max(0, seconds);
    }

    private static String resolveExtension(final String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw new BusinessException(ChatMediaErrorCode.IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED,
                    "unhandled contentType=" + contentType);
        };
    }

    private static boolean isSafeRobotId(final String robotId) {
        for (int i = 0; i < robotId.length(); i++) {
            final char c = robotId.charAt(i);
            final boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
                    (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
