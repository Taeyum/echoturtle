package kr.echoturtle.monolithicapp.iot.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * IoT 디바이스가 사진 업로드용 presigned URL 을 요청할 때 본문.
 *
 * <pre>{@code
 * POST /api/v1/iot/media/presigned
 * X-IoT-API-Key: <env IOT_API_KEY>
 * Content-Type: application/json
 *
 * {
 *   "robot_id": "turtle_small_001",
 *   "content_type": "image/jpeg"
 * }
 * }</pre>
 *
 * @param robotId     로봇 식별자 (S3 객체 키 prefix 에 포함). 영문/숫자/_- 만 허용
 * @param contentType MIME type (지원: image/jpeg, image/png, image/webp)
 * @since 2026-05
 */
public record IotPresignedUrlRequest(

        @NotBlank
        @Size(max = 64)
        @JsonProperty("robot_id")
        String robotId,

        @NotBlank
        @JsonProperty("content_type")
        String contentType
) {
}
