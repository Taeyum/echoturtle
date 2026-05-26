package kr.echoturtle.monolithicapp.iot.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.iot.config.IotMediaStorageProperties;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link IotMediaStorageService} 단위 테스트.
 *
 * <p>Spring context 없이 {@code @TempDir} 로 격리된 base 디렉토리를 주입하여 검증한다.
 * MIME sniffing(magic number), 크기 제한, path traversal 방어, store/load round-trip 등
 * 보안 정책 핵심 시나리오를 모두 다룬다.</p>
 *
 * @since 2026-05
 */
@DisplayName("IotMediaStorageService")
class IotMediaStorageServiceTest {

    @TempDir
    Path baseDir;

    private IotMediaStorageService sut;

    @BeforeEach
    void setUp() throws Exception {
        final IotMediaStorageProperties props = new IotMediaStorageProperties(
                this.baseDir,
                DataSize.ofMegabytes(3),
                List.of("image/jpeg", "image/png", "image/webp")
        );
        this.sut = new IotMediaStorageService(props);
        // @PostConstruct 은 Spring context 없이는 호출되지 않으므로 직접 트리거
        invokeInit(this.sut);
    }

    // ---------------------------------------------------------------
    // store(...) — 성공 케이스
    // ---------------------------------------------------------------

    @Test
    @DisplayName("store_jpeg_success — 정상 JPEG 헤더 → StoredMedia 반환 + 디스크 파일 생성")
    void store_jpeg_success() {
        final byte[] body = padToBytes(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x10, 0x4A, 0x46}, 256);
        final MultipartFile file = new MockMultipartFile("file", "x.jpg", "image/jpeg", body);

        final IotMediaStorageService.StoredMedia stored = this.sut.store(file);

        assertThat(stored.key()).endsWith(".jpg");
        assertThat(stored.publicUrl()).startsWith("/api/v1/iot/media/binary?key=");
        assertThat(this.sut.exists(stored.key())).isTrue();
        assertThat(this.baseDir.resolve(stored.key())).exists();
    }

    @Test
    @DisplayName("store_png_success — 정상 PNG 헤더 → 성공")
    void store_png_success() {
        final byte[] body = padToBytes(new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00
        }, 128);
        final MultipartFile file = new MockMultipartFile("file", "x.png", "image/png", body);

        final IotMediaStorageService.StoredMedia stored = this.sut.store(file);

        assertThat(stored.key()).endsWith(".png");
        assertThat(this.sut.exists(stored.key())).isTrue();
    }

    @Test
    @DisplayName("store_webp_success — 정상 WebP (RIFF....WEBP) → 성공")
    void store_webp_success() {
        // 0-3: "RIFF", 4-7: 가짜 size, 8-11: "WEBP"
        final byte[] header = new byte[]{
                'R', 'I', 'F', 'F',
                0x12, 0x34, 0x56, 0x78,
                'W', 'E', 'B', 'P'
        };
        final byte[] body = padToBytes(header, 256);
        final MultipartFile file = new MockMultipartFile("file", "x.webp", "image/webp", body);

        final IotMediaStorageService.StoredMedia stored = this.sut.store(file);

        assertThat(stored.key()).endsWith(".webp");
        assertThat(this.sut.exists(stored.key())).isTrue();
    }

    // ---------------------------------------------------------------
    // store(...) — 검증 실패 케이스
    // ---------------------------------------------------------------

    @Test
    @DisplayName("store_invalid_mime_rejected — GIF magic number → MediaValidationException(IOT_MEDIA_MIME_INVALID)")
    void store_invalid_mime_rejected() {
        // GIF87a 헤더 — declared contentType 도 허용 외
        final byte[] body = padToBytes(new byte[]{'G', 'I', 'F', '8', '7', 'a'}, 64);
        final MultipartFile file = new MockMultipartFile("file", "x.gif", "image/gif", body);

        assertThatThrownBy(() -> this.sut.store(file))
                .isInstanceOf(MediaValidationException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_MIME_INVALID);
    }

    @Test
    @DisplayName("store_exceeds_max_size_rejected — 4MB 파일(max 3MB) → MediaValidationException(IOT_MEDIA_FILE_TOO_LARGE)")
    void store_exceeds_max_size_rejected() {
        final byte[] body = new byte[4 * 1024 * 1024];
        // 정상 JPEG 헤더로 시작해도 크기 검증이 먼저 거부해야 함
        body[0] = (byte) 0xFF;
        body[1] = (byte) 0xD8;
        body[2] = (byte) 0xFF;
        final MultipartFile file = new MockMultipartFile("file", "big.jpg", "image/jpeg", body);

        assertThatThrownBy(() -> this.sut.store(file))
                .isInstanceOf(MediaValidationException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_FILE_TOO_LARGE);
    }

    @Test
    @DisplayName("store_mime_spoofing_rejected — declared image/jpeg 인데 본문은 GIF → 거부")
    void store_mime_spoofing_rejected() {
        final byte[] body = padToBytes(new byte[]{'G', 'I', 'F', '8', '9', 'a'}, 64);
        // contentType 헤더는 jpeg 라고 거짓말, 본문은 GIF
        final MultipartFile file = new MockMultipartFile("file", "spoof.jpg", "image/jpeg", body);

        assertThatThrownBy(() -> this.sut.store(file))
                .isInstanceOf(MediaValidationException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_MIME_INVALID);
    }

    // ---------------------------------------------------------------
    // load(...) — 보안 / 정상 경로
    // ---------------------------------------------------------------

    @Test
    @DisplayName("load_path_traversal_blocked — key=../etc/passwd → MediaValidationException(IOT_MEDIA_OBJECT_KEY_INVALID)")
    void load_path_traversal_blocked() {
        assertThatThrownBy(() -> this.sut.load("../etc/passwd"))
                .isInstanceOf(MediaValidationException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID);
    }

    @Test
    @DisplayName("load_not_found — 존재하지 않는 key → MediaNotFoundException")
    void load_not_found() {
        assertThatThrownBy(() -> this.sut.load("2026/05/22/nonexistent.jpg"))
                .isInstanceOf(MediaNotFoundException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_NOT_FOUND);
    }

    @Test
    @DisplayName("load_success — store → load round-trip 동일 바이트")
    void load_success() throws IOException {
        final byte[] original = padToBytes(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, 1024);
        final MultipartFile file = new MockMultipartFile("file", "rt.jpg", "image/jpeg", original);

        final IotMediaStorageService.StoredMedia stored = this.sut.store(file);

        final Resource loaded = this.sut.load(stored.key());
        try (InputStream in = loaded.getInputStream()) {
            final ByteArrayOutputStream bos = new ByteArrayOutputStream();
            in.transferTo(bos);
            assertThat(bos.toByteArray()).isEqualTo(original);
        }
    }

    // ---------------------------------------------------------------
    // resolveSafe(...) — 보안 정규화
    // ---------------------------------------------------------------

    @Test
    @DisplayName("resolveSafe_normalizes_correctly — '2026/./05/../05/22/abc.jpg' → '2026/05/22/abc.jpg'")
    void resolveSafe_normalizes_correctly() {
        // package-private 접근으로 직접 호출
        final Path resolved = this.sut.resolveSafe("2026/./05/../05/22/abc.jpg");

        assertThat(resolved).isEqualTo(this.baseDir.resolve("2026/05/22/abc.jpg").normalize());
        assertThat(resolved.startsWith(this.baseDir.toAbsolutePath().normalize())).isTrue();
    }

    @Test
    @DisplayName("resolveSafe — absolute path 거부 (MediaValidationException)")
    void resolveSafe_absolute_rejected() {
        assertThatThrownBy(() -> this.sut.resolveSafe("/etc/passwd"))
                .isInstanceOf(MediaValidationException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID);
    }

    @Test
    @DisplayName("resolveSafe — blank key 거부 (MediaValidationException)")
    void resolveSafe_blank_rejected() {
        assertThatThrownBy(() -> this.sut.resolveSafe(""))
                .isInstanceOf(MediaValidationException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID);
    }

    @Test
    @DisplayName("exists — 저장 후 true, 존재 안 함 false, traversal 시 MediaValidationException")
    void exists_behavior() {
        final byte[] body = padToBytes(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, 16);
        final MultipartFile file = new MockMultipartFile("file", "x.jpg", "image/jpeg", body);
        final IotMediaStorageService.StoredMedia stored = this.sut.store(file);

        assertThat(this.sut.exists(stored.key())).isTrue();
        assertThat(this.sut.exists("2026/01/01/missing.jpg")).isFalse();
        assertThatThrownBy(() -> this.sut.exists("../../etc/passwd"))
                .isInstanceOf(MediaValidationException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_OBJECT_KEY_INVALID);
    }

    // ---------------------------------------------------------------
    // 헬퍼
    // ---------------------------------------------------------------

    /** {@code @PostConstruct} 메서드 {@code init()} 을 reflection 으로 호출 (package-private). */
    private static void invokeInit(final IotMediaStorageService sut) throws Exception {
        final Method m = IotMediaStorageService.class.getDeclaredMethod("init");
        m.setAccessible(true);
        m.invoke(sut);
    }

    /**
     * 헤더 바이트를 {@code totalLen} 길이로 0 패딩한다.
     *
     * @param header 매직 넘버 시작 바이트들
     * @param totalLen 패딩 후 전체 길이
     * @return 패딩된 본문
     */
    private static byte[] padToBytes(final byte[] header, final int totalLen) {
        final byte[] out = new byte[Math.max(totalLen, header.length)];
        System.arraycopy(header, 0, out, 0, header.length);
        return out;
    }

}
