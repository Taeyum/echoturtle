package kr.echoturtle.chatmedia.domain;

/**
 * 사진 삭제 처리 상태.
 *
 * <p>메타데이터 soft delete 와 object storage cleanup 재시도를 분리하기 위해 사용한다.</p>
 *
 * @since 2026-05-13
 */
public enum PhotoDeleteStatus {

    /** 정상 사진. */
    ACTIVE,

    /** 삭제 요청이 접수되어 조회에서 제외되고 storage cleanup 대기 중인 상태. */
    DELETE_REQUESTED,

    /** storage cleanup 재시도 실패 상태. */
    STORAGE_DELETE_FAILED,

    /** storage object cleanup 까지 완료된 상태. */
    DELETED
}
