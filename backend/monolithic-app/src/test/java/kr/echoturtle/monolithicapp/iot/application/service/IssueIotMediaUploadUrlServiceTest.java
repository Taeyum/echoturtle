package kr.echoturtle.monolithicapp.iot.application.service;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.crosscut.s3.S3PresignedUrlIssuer;
import kr.echoturtle.monolithicapp.crosscut.s3.S3PresignedUrlIssuer.PresignedUploadUrl;
import kr.echoturtle.monolithicapp.crosscut.s3.S3Properties;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlCommand;
import kr.echoturtle.monolithicapp.iot.application.port.in.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlResult;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("IssueIotMediaUploadUrlService")
class IssueIotMediaUploadUrlServiceTest {

    @Mock
    private S3PresignedUrlIssuer s3PresignedUrlIssuer;
    @Mock
    private UuidV7Generator uuidV7Generator;

    private S3Properties s3Properties;
    private IssueIotMediaUploadUrlService sut;

    private static final String PHOTO_BASE_URL = "https://echoturtle.kr";

    @BeforeEach
    void setUp() {
        this.s3Properties = new S3Properties(
                null, "ap-northeast-2", "echoturtle-media",
                "ak", "sk", "", 300L, false);
        this.sut = new IssueIotMediaUploadUrlService(s3PresignedUrlIssuer, s3Properties, uuidV7Generator, PHOTO_BASE_URL);
    }

    @Test
    @DisplayName("정상 발급 — object key prefix 가 iot/trash/{robotId}/ 로 시작")
    void issue_happyPath_returnsValidObjectKey() {
        final UUID fixed = UUID.fromString("01950000-0000-7000-8000-000000000001");
        when(uuidV7Generator.next()).thenReturn(fixed);
        when(s3PresignedUrlIssuer.issueUploadUrl(any(), eq("image/jpeg"), any(Duration.class)))
                .thenAnswer(inv -> new PresignedUploadUrl(
                        "https://presigned.example/" + inv.getArgument(0),
                        inv.getArgument(0),
                        300L));

        final IssueIotMediaUploadUrlResult result = sut.issue(
                new IssueIotMediaUploadUrlCommand("turtle_small_001", "image/jpeg"));

        assertThat(result.objectKey()).startsWith("iot/trash/turtle_small_001/");
        assertThat(result.objectKey()).endsWith(".jpg");
        assertThat(result.uploadUrl()).startsWith("https://presigned.example/");
        assertThat(result.imageUrl())
                .startsWith(PHOTO_BASE_URL + "/api/v1/iot/media/binary?key=")
                .contains("iot%2Ftrash%2Fturtle_small_001%2F");
        assertThat(result.expiresIn()).isEqualTo(300L);
    }

    @Test
    @DisplayName("imageUrl 은 백엔드 binary relay 엔드포인트로 — S3 publicUrl 영향 없음")
    void issue_imageUrl_isAlwaysBackendRelay() {
        this.s3Properties = new S3Properties(
                null, "ap-northeast-2", "echoturtle-media",
                "ak", "sk", "https://cdn.echoturtle.kr/", 300L, false);
        this.sut = new IssueIotMediaUploadUrlService(
                s3PresignedUrlIssuer, s3Properties, uuidV7Generator, PHOTO_BASE_URL);

        when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
        when(s3PresignedUrlIssuer.issueUploadUrl(any(), any(), any()))
                .thenAnswer(inv -> new PresignedUploadUrl(
                        "https://presigned.example/" + inv.getArgument(0),
                        inv.getArgument(0), 300L));

        final IssueIotMediaUploadUrlResult result = sut.issue(
                new IssueIotMediaUploadUrlCommand("turtle_big_001", "image/png"));

        assertThat(result.imageUrl())
                .startsWith(PHOTO_BASE_URL + "/api/v1/iot/media/binary?key=")
                .doesNotContain("cdn.echoturtle.kr");
        assertThat(result.objectKey()).endsWith(".png");
    }

    @Test
    @DisplayName("지원하지 않는 contentType 은 BusinessException")
    void issue_unsupportedContentType_throws() {
        assertThatThrownBy(() -> sut.issue(
                new IssueIotMediaUploadUrlCommand("turtle_small_001", "application/zip")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_CONTENT_TYPE_UNSUPPORTED);
    }

    @Test
    @DisplayName("robotId 가 공백/특수문자 포함이면 BusinessException")
    void issue_invalidRobotId_throws() {
        assertThatThrownBy(() -> sut.issue(
                new IssueIotMediaUploadUrlCommand("", "image/jpeg")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_REQUEST_INVALID);

        assertThatThrownBy(() -> sut.issue(
                new IssueIotMediaUploadUrlCommand("turtle/../../etc/passwd", "image/jpeg")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(IotErrorCode.IOT_MEDIA_REQUEST_INVALID);
    }

    @Test
    @DisplayName("contentType 이 issueUploadUrl 에 그대로 전달")
    void issue_passesContentTypeToIssuer() {
        when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
        when(s3PresignedUrlIssuer.issueUploadUrl(any(), eq("image/webp"), any()))
                .thenAnswer(inv -> new PresignedUploadUrl(
                        "https://presigned.example",
                        inv.getArgument(0), 300L));

        sut.issue(new IssueIotMediaUploadUrlCommand("t1", "image/webp"));

        // The mock's eq("image/webp") would only match if contentType was passed correctly
        // implicitly verified by the matcher above
        assertThat(true).isTrue();
    }
}
