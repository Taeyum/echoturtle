package kr.echoturtle.monolithicapp.iot.application;

import jakarta.annotation.PostConstruct;
import kr.echoturtle.monolithicapp.iot.config.IotMediaStorageProperties;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.UUID;

/**
 * IoT 미디어 로컬 디스크 저장 서비스.
 *
 * <p>S3 비공개 객체 저장 + presigned URL 패턴을 폐기하고, 디바이스가 멀티파트 POST 로 백엔드에 직접
 * 업로드한 파일을 호스트 디스크({@link IotMediaStorageProperties#path()}) 에 저장한다.
 * 조회는 {@code GET /api/v1/iot/media/binary?key=...} 를 통해 동일 base 디렉토리에서 읽어 relay 한다.</p>
 *
 * <h2>저장 경로</h2>
 * <p>{@code {basePath}/yyyy/MM/dd/{uuid}.{ext}} 형태로 디스크에 기록한다.
 * 키({@code yyyy/MM/dd/{uuid}.{ext}}) 자체는 외부에 노출되어 binary relay 요청 시 그대로 전달된다.</p>
 *
 * <h2>보안 정책</h2>
 * <ul>
 *   <li><b>MIME sniffing</b> — {@code Content-Type} 헤더는 신뢰하지 않고 파일 본문 첫 12바이트의
 *       magic number 를 검사한다. {@code allowedMime} 와 일치하지 않으면 거부.</li>
 *   <li><b>크기 제한</b> — {@link IotMediaStorageProperties#maxFileSize()} 초과 시 거부 (HTTP 413).</li>
 *   <li><b>Path traversal 방어</b> — {@link #resolveSafe(String)} 가
 *       {@code path.normalize().startsWith(basePath)} 를 강제하여 base 디렉토리 밖으로 못 빠져나가게 막는다.</li>
 *   <li><b>키 무작위성</b> — 키는 서버가 {@link UUID#randomUUID()} 로 생성하여 디바이스가 임의 키를
 *       강제 못 하게 한다 (저장 단계).</li>
 * </ul>
 *
 * @since 2026-05
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IotMediaStorageService {

    /** binary relay 엔드포인트 — 저장 후 디바이스/프론트가 GET 으로 가져갈 경로. */
    private static final String BINARY_RELAY_PATH = "/api/v1/iot/media/binary";

    /** 디렉토리 prefix 의 날짜 포맷 (UTC). */
    private static final DateTimeFormatter DATE_PREFIX = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    /** MIME sniffing 에 필요한 최소 헤더 길이. WebP 의 8-11바이트 "WEBP" 검사까지 커버. */
    private static final int MIME_SNIFF_HEADER_LENGTH = 12;

    private final IotMediaStorageProperties properties;

    /** 캐시된 normalize 된 base 경로 — path traversal 검증에 재사용. */
    private Path basePath;

    /**
     * Bean 초기화 시 base 디렉토리를 보장 생성하고 normalize 된 절대경로를 캐싱한다.
     *
     * @throws IOException 디렉토리 생성 실패 (퍼미션 / 디스크 등)
     */
    @PostConstruct
    void init() throws IOException {
        this.basePath = this.properties.path().toAbsolutePath().normalize();
        Files.createDirectories(this.basePath);
        log.info("iot.media.storage initialized basePath={} maxFileSize={} allowedMime={}",
                this.basePath, this.properties.maxFileSize(), this.properties.allowedMime());
    }

    /**
     * 멀티파트 업로드 파일을 검증하고 호스트 디스크에 저장한다.
     *
     * @param file 디바이스가 보낸 multipart 파일 (필드명 {@code file})
     * @return 저장 결과 — 외부 노출 키 + binary relay public URL
     * @throws MediaValidationException 크기 / MIME 검증 실패
     */
    public StoredMedia store(final MultipartFile file) {
        validatePresent(file);
        validateSize(file);

        final byte[] header = readHeader(file);
        final String sniffedMime = sniff(header);
        if (sniffedMime == null || !this.properties.allowedMime().contains(sniffedMime)) {
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_MIME_INVALID,
                    "허용되지 않는 이미지 헤더 — declaredContentType=" + file.getContentType()
                            + " sniffed=" + sniffedMime);
        }

        final String extension = extensionFor(sniffedMime);
        final String prefix = LocalDate.now().format(DATE_PREFIX);
        final String key = "%s/%s.%s".formatted(prefix, UUID.randomUUID(), extension);
        final Path target = resolveSafe(key);

        try {
            Files.createDirectories(target.getParent());
            try (var in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (final IOException ex) {
            log.warn("iot.media.storage write_failed key={} error={}", key, ex.getMessage());
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_STORE_FAILED,
                    "디스크 저장 실패 — key=" + key + " cause=" + ex.getMessage());
        }

        log.debug("iot.media.storage stored key={} size={}B mime={}",
                key, file.getSize(), sniffedMime);
        return new StoredMedia(key, composeRelayUrl(key));
    }

    /**
     * 키에 해당하는 디스크 파일을 {@link FileSystemResource} 로 반환한다.
     *
     * @param key {@code store()} 가 반환한 외부 키 (예: {@code 2026/05/22/{uuid}.jpg})
     * @return 파일 리소스
     * @throws MediaValidationException path traversal 의심 등 키 형식 오류
     * @throws MediaNotFoundException 파일이 존재하지 않음
     */
    public Resource load(final String key) {
        final Path resolved = resolveSafe(key);
        if (!Files.exists(resolved) || !Files.isRegularFile(resolved)) {
            throw new MediaNotFoundException(key);
        }
        return new FileSystemResource(resolved);
    }

    /**
     * 키에 해당하는 디스크 파일이 존재하는지 여부.
     *
     * <p>path traversal 검증을 통과하지 못한 키는 {@code false} 대신 {@link MediaValidationException}
     * 으로 응답한다 (silently false 처리하면 호출 측에서 검증 미흡을 인지 못 함).</p>
     *
     * @param key 외부 키
     * @return 존재 여부
     * @throws MediaValidationException path traversal 의심 등 키 형식 오류
     */
    public boolean exists(final String key) {
        final Path resolved = resolveSafe(key);
        return Files.exists(resolved) && Files.isRegularFile(resolved);
    }

    /**
     * 외부 키를 base 디렉토리 내부 경로로 안전하게 resolve 한다.
     *
     * <p>{@code ../} 같은 traversal 시도는 {@link Path#normalize()} 후 base prefix 검증으로 차단된다.
     * 키가 비어있거나 {@code /} 로 시작하면 즉시 거부.</p>
     *
     * <p>거부 사유는 모두 {@link MediaValidationException}({@link IotErrorCode#IOT_MEDIA_OBJECT_KEY_INVALID})
     * 으로 통일한다. {@code SecurityException} 을 던지면 {@code BusinessException} 계열이 아니라
     * {@code GlobalExceptionHandler} 의 catch-all 에 흡수되어 500 으로 마스킹된다 — 클라이언트가
     * 즉시 400 으로 인지하도록 도메인 예외로 교체.</p>
     *
     * @param key 외부 키
     * @return base 디렉토리 내부의 절대 normalize 경로
     * @throws MediaValidationException 빈 key / 절대경로 / 백슬래시 / 널바이트 / traversal 의심
     */
    Path resolveSafe(final String key) {
        if (key == null || key.isBlank()) {
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID,
                    "빈 key 거부");
        }
        // 절대경로 / 백슬래시 / 널바이트 등 조작 시도 사전 차단
        if (key.startsWith("/") || key.startsWith("\\") || key.indexOf('\0') >= 0) {
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID,
                    "허용되지 않는 key 형식 — key=" + key);
        }

        final Path resolved = this.basePath.resolve(key).normalize();
        if (!resolved.startsWith(this.basePath)) {
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID,
                    "path traversal 의심 — key=" + key + " resolved=" + resolved);
        }
        return resolved;
    }

    /**
     * 디바이스가 보낸 multipart 가 비어있는지 검증한다.
     *
     * @param file multipart 파일
     */
    private static void validatePresent(final MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_REQUEST_INVALID,
                    "업로드 파일이 비어있습니다");
        }
    }

    /**
     * 파일 크기가 {@link IotMediaStorageProperties#maxFileSize()} 이내인지 검증한다.
     *
     * @param file multipart 파일
     */
    private void validateSize(final MultipartFile file) {
        final long max = this.properties.maxFileSize().toBytes();
        if (file.getSize() > max) {
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_FILE_TOO_LARGE,
                    "파일 크기 초과 — size=" + file.getSize() + " max=" + max);
        }
    }

    /**
     * multipart 본문에서 magic number 검사를 위한 첫 {@value #MIME_SNIFF_HEADER_LENGTH} 바이트를 읽는다.
     *
     * <p>파일이 헤더 길이보다 작으면 그대로 짧은 배열을 반환한다 — sniff 단계에서 {@code null} 처리.</p>
     */
    private static byte[] readHeader(final MultipartFile file) {
        try {
            final byte[] body = file.getBytes();
            if (body.length <= MIME_SNIFF_HEADER_LENGTH) {
                return body;
            }
            return Arrays.copyOf(body, MIME_SNIFF_HEADER_LENGTH);
        } catch (final IOException ex) {
            throw new MediaValidationException(IotErrorCode.IOT_MEDIA_STORE_FAILED,
                    "업로드 본문 읽기 실패 — " + ex.getMessage());
        }
    }

    /**
     * magic number 로 MIME type 을 추론한다. 지원: JPEG / PNG / WebP.
     *
     * <ul>
     *   <li>JPEG: {@code FF D8 FF}</li>
     *   <li>PNG:  {@code 89 50 4E 47 0D 0A 1A 0A}</li>
     *   <li>WebP: 0-3바이트 {@code RIFF} + 8-11바이트 {@code WEBP}</li>
     * </ul>
     *
     * @param header 본문 첫 {@value #MIME_SNIFF_HEADER_LENGTH} 바이트 (또는 더 짧음)
     * @return 추론된 MIME, 매칭 안 되면 {@code null}
     */
    static String sniff(final byte[] header) {
        if (header == null) return null;

        // JPEG: FF D8 FF
        if (header.length >= 3
                && (header[0] & 0xFF) == 0xFF
                && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (header.length >= 8
                && (header[0] & 0xFF) == 0x89
                && header[1] == 'P'
                && header[2] == 'N'
                && header[3] == 'G'
                && (header[4] & 0xFF) == 0x0D
                && (header[5] & 0xFF) == 0x0A
                && (header[6] & 0xFF) == 0x1A
                && (header[7] & 0xFF) == 0x0A) {
            return "image/png";
        }

        // WebP: "RIFF" .... "WEBP"
        if (header.length >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
            return "image/webp";
        }

        return null;
    }

    /**
     * sniff 결과 MIME 에 대응하는 파일 확장자를 반환한다.
     *
     * @param mime image/jpeg | image/png | image/webp
     * @return jpg | png | webp
     */
    private static String extensionFor(final String mime) {
        return switch (mime) {
            case "image/jpeg" -> "jpg";
            case "image/png"  -> "png";
            case "image/webp" -> "webp";
            default -> throw new MediaValidationException(IotErrorCode.IOT_MEDIA_MIME_INVALID,
                    "확장자 매핑 누락 — mime=" + mime);
        };
    }

    /**
     * 외부 키를 백엔드 binary relay public URL 로 변환한다.
     *
     * <p>슬래시는 URL path 의미를 깨지 않도록 보존하고 나머지 문자만 percent-encode 한다.</p>
     */
    private static String composeRelayUrl(final String key) {
        final String[] segments = key.split("/");
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) sb.append('/');
            sb.append(URLEncoder.encode(segments[i], StandardCharsets.UTF_8));
        }
        return BINARY_RELAY_PATH + "?key=" + sb;
    }

    /**
     * 디스크에 저장된 IoT 미디어 1건의 결과.
     *
     * @param key       base 디렉토리 기준 상대 경로 키 (예: {@code 2026/05/22/{uuid}.jpg})
     * @param publicUrl 백엔드 binary relay public URL (예: {@code /api/v1/iot/media/binary?key=...})
     */
    public record StoredMedia(String key, String publicUrl) {

        /**
         * 컴팩트 생성자 — null/blank 입력 방어.
         *
         * @param key       base 디렉토리 기준 상대 경로 키
         * @param publicUrl 백엔드 binary relay public URL
         */
        public StoredMedia {
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("key 는 필수입니다");
            }
            if (publicUrl == null || publicUrl.isBlank()) {
                throw new IllegalArgumentException("publicUrl 은 필수입니다");
            }
        }
    }

}
