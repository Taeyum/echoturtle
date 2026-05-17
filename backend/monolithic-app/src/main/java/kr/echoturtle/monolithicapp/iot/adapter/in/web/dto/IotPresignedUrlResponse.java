package kr.echoturtle.monolithicapp.iot.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * IoT 디바이스의 presigned URL 발급 요청에 대한 응답.
 *
 * <pre>{@code
 * {
 *   "upload_url": "https://echoturtle-media.s3.ap-northeast-2.amazonaws.com/iot/trash/...?X-Amz-Algorithm=...",
 *   "image_url":  "https://echoturtle-media.s3.ap-northeast-2.amazonaws.com/iot/trash/.../{uuidv7}.jpg",
 *   "object_key": "iot/trash/turtle_small_001/{uuidv7}.jpg",
 *   "expires_in": 300
 * }
 * }</pre>
 *
 * @param uploadUrl  디바이스가 PUT 으로 이미지를 업로드할 presigned URL (TTL 지나면 무효)
 * @param imageUrl   업로드 완료 후 영구 접근 가능한 public URL — MQTT envelope 의 image_url 에 그대로 넣을 값
 * @param objectKey  S3 객체 키 (감사/디버깅용)
 * @param expiresIn  uploadUrl 의 유효 기간 (초)
 * @since 2026-05
 */
public record IotPresignedUrlResponse(

        @JsonProperty("upload_url")
        String uploadUrl,

        @JsonProperty("image_url")
        String imageUrl,

        @JsonProperty("object_key")
        String objectKey,

        @JsonProperty("expires_in")
        long expiresIn
) {
}
