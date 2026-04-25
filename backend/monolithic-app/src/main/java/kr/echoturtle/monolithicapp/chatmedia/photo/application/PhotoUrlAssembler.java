package kr.echoturtle.monolithicapp.chatmedia.photo.application;

import java.util.UUID;

/**
 * 사진 접근 URL 조립 포트.
 *
 * <p>raidId와 photoId를 조합하여 클라이언트에 노출할 이미지 URL을 생성한다.
 * 구현체 교체로 S3 직접 링크, CDN 링크, 백엔드 스트림 릴레이 등 전략을 분리한다.</p>
 *
 * @since 2026-04-26
 */
public interface PhotoUrlAssembler {

    /**
     * 사진 접근 URL을 조립한다.
     *
     * @param raidId  사진이 속한 레이드 ID
     * @param photoId 사진 ID
     * @return 클라이언트에 노출할 사진 접근 URL
     * @since 2026-04-26
     */
    String assemble(UUID raidId, UUID photoId);
}
