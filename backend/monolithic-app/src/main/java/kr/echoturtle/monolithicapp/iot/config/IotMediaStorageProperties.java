package kr.echoturtle.monolithicapp.iot.config;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;
import java.util.List;

/**
 * IoT 미디어 로컬 디스크 저장 설정 Properties — {@code iot.media.storage.*} prefix 에 바인딩된다.
 *
 * <p>{@code @ConfigurationPropertiesScan} ({@link kr.echoturtle.monolithicapp.MonolithicAppApplication})
 * 으로 자동 등록되어 별도 {@code @EnableConfigurationProperties} 가 필요 없다.</p>
 *
 * <p>운영 컨테이너 내부 절대경로 {@code /var/echoturtle/iot-media} 는 호스트
 * {@code /home/ubuntu/iot-media} 에 bind mount 된다. 디스크 폴더 구조는
 * {@code yyyy/MM/dd/{uuid}.{ext}} 형태로 저장 서비스가 생성한다.</p>
 *
 * <p>S3 의 비공개 객체 저장을 폐기하고 백엔드 호스트 디스크에 직접 저장 + 동일 binary relay
 * 엔드포인트({@code /api/v1/iot/media/binary?key=...}) 로 노출하는 패턴으로 전환된다.</p>
 *
 * @param path         디스크 base 디렉토리 (절대경로, 컨테이너 내부 기준). 예: {@code /var/echoturtle/iot-media}
 * @param maxFileSize  업로드 1건 최대 크기 (Spring {@link DataSize} 문자열). 예: {@code 3MB}
 * @param allowedMime  허용 MIME type whitelist. 예: {@code [image/jpeg, image/png, image/webp]}
 * @since 2026-05
 */
@Validated
@ConfigurationProperties(prefix = "iot.media.storage")
public record IotMediaStorageProperties(

        @NotNull
        Path path,

        @NotNull
        DataSize maxFileSize,

        @NotEmpty
        List<String> allowedMime
) {
}
