package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 백엔드 스트림 릴레이 방식의 사진 URL 조립기.
 *
 * <p>S3 직접 링크 대신 백엔드 binary 엔드포인트를 경유하여 사진을 제공한다.
 * 이 전략은 S3 버킷을 비공개로 유지한 채 백엔드에서 인증·권한 검사를 수행할 수 있도록 한다.
 * base URL은 {@code app.photo.base-url} 프로퍼티에서 주입받아 환경별로 교체 가능하다.</p>
 *
 * @since 2026-04-26
 */
@Component
public class BackendStreamRelayPhotoUrlAssembler implements PhotoUrlAssembler {

    private final String baseUrl;

    /**
     * base URL을 주입받아 조립기를 초기화한다.
     *
     * @param baseUrl 사진 binary 엔드포인트의 base URL ({@code app.photo.base-url})
     * @since 2026-04-26
     */
    public BackendStreamRelayPhotoUrlAssembler(
            @Value("${app.photo.base-url}") final String baseUrl
    ) {
        this.baseUrl = baseUrl;
    }

    /**
     * {@inheritDoc}
     *
     * <p>조립 패턴: {@code {baseUrl}/api/v1/chat/raids/{raidId}/photos/{photoId}/binary}</p>
     *
     * @since 2026-04-26
     */
    @Override
    public String assemble(final UUID raidId, final UUID photoId) {
        return "%s/api/v1/chat/raids/%s/photos/%s/binary".formatted(this.baseUrl, raidId, photoId);
    }
}
