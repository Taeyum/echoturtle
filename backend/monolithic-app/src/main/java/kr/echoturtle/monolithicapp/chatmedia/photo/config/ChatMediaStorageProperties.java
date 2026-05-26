package kr.echoturtle.monolithicapp.chatmedia.photo.config;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;
import java.util.List;

/**
 * 채팅 사진 로컬 디스크 저장 설정 Properties — {@code chat-media.storage.*} prefix 에 바인딩된다.
 *
 * <p>{@code @ConfigurationPropertiesScan} ({@link kr.echoturtle.monolithicapp.MonolithicAppApplication})
 * 으로 자동 등록되어 별도 {@code @EnableConfigurationProperties} 가 필요 없다.</p>
 *
 * <p>운영 컨테이너 내부 절대경로 {@code /var/echoturtle/chat-media} 는 호스트
 * {@code /home/ubuntu/chat-media} 에 bind mount 된다. 디스크 폴더 구조는
 * {@code yyyy/MM/dd/{uuid}.{ext}} 형태로 저장 서비스가 생성한다.</p>
 *
 * <p>2026-05 Phase 8-B-2: S3 비공개 객체 저장 + presigned PUT URL 패턴을 폐기하고
 * 백엔드가 multipart/form-data 로 직접 수신하여 호스트 디스크에 저장하는 패턴으로 전환된다.
 * 조회는 기존 {@code /api/v1/chat/raids/{raidId}/photos/{photoId}/binary} 엔드포인트가
 * 권한 검증 + 디스크 read 후 relay 한다 (S3 비공개 유지 → 디스크 비공개 유지).</p>
 *
 * <p>IoT 미디어({@code iot.media.storage}) 와 별도 base 디렉토리를 사용하여 도메인 경계를
 * 명확히 한다. 백업 / prune 정책도 도메인별로 독립 적용 가능하다.</p>
 *
 * @param path         디스크 base 디렉토리 (절대경로, 컨테이너 내부 기준). 예: {@code /var/echoturtle/chat-media}
 * @param maxFileSize  업로드 1건 최대 크기 (Spring {@link DataSize} 문자열). 예: {@code 5MB}
 * @param allowedMime  허용 MIME type whitelist. 예: {@code [image/jpeg, image/png, image/webp]}
 * @since 2026-05
 */
@Validated
@ConfigurationProperties(prefix = "chat-media.storage")
public record ChatMediaStorageProperties(

        @NotNull
        Path path,

        @NotNull
        DataSize maxFileSize,

        @NotEmpty
        List<String> allowedMime
) {
}
