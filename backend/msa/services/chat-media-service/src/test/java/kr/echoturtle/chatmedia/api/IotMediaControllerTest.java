package kr.echoturtle.chatmedia.api;

import kr.echoturtle.chatmedia.api.dto.IotPresignedUrlRequest;
import kr.echoturtle.chatmedia.api.dto.IotPresignedUrlResponse;
import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase;
import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlCommand;
import kr.echoturtle.chatmedia.application.port.IssueIotMediaUploadUrlUseCase.IssueIotMediaUploadUrlResult;
import kr.echoturtle.chatmedia.error.ChatMediaErrorCode;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * IotMediaController 단위 테스트.
 *
 * @since 2026-05
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("IotMediaController")
class IotMediaControllerTest {

    @Mock
    private IssueIotMediaUploadUrlUseCase issueIotMediaUploadUrl;

    @InjectMocks
    private IotMediaController controller;

    @Nested
    @DisplayName("issuePresignedUrl")
    class IssuePresignedUrl {

        @Test
        @DisplayName("Happy: 정상 요청 시 200 OK + IotPresignedUrlResponse 반환")
        void validRequest_returns200() {
            final IotPresignedUrlRequest request = new IotPresignedUrlRequest("turtle_001", "image/jpeg");
            final IssueIotMediaUploadUrlResult result = new IssueIotMediaUploadUrlResult(
                    "https://s3.example.com/presigned-put",
                    "http://localhost:8080/api/v1/iot/media/binary?key=iot%2Ftrash%2Fturtle_001%2Fabc.jpg",
                    "iot/trash/turtle_001/abc.jpg",
                    300L
            );
            given(issueIotMediaUploadUrl.issue(new IssueIotMediaUploadUrlCommand("turtle_001", "image/jpeg")))
                    .willReturn(result);

            final ResponseEntity<IotPresignedUrlResponse> response = controller.issuePresignedUrl(request);

            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().uploadUrl()).isEqualTo("https://s3.example.com/presigned-put");
            assertThat(response.getBody().objectKey()).isEqualTo("iot/trash/turtle_001/abc.jpg");
            assertThat(response.getBody().expiresIn()).isEqualTo(300L);
        }

        @Test
        @DisplayName("Negative: UseCase 에서 IOT_MEDIA_REQUEST_INVALID 예외 시 propagation")
        void useCaseThrows_propagatesException() {
            final IotPresignedUrlRequest request = new IotPresignedUrlRequest("bad id!", "image/jpeg");
            given(issueIotMediaUploadUrl.issue(new IssueIotMediaUploadUrlCommand("bad id!", "image/jpeg")))
                    .willThrow(new BusinessException(ChatMediaErrorCode.IOT_MEDIA_REQUEST_INVALID));

            assertThatThrownBy(() -> controller.issuePresignedUrl(request))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(ChatMediaErrorCode.IOT_MEDIA_REQUEST_INVALID));
        }
    }
}
