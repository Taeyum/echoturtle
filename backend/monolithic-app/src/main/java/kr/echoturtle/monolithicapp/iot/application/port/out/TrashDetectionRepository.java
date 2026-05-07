package kr.echoturtle.monolithicapp.iot.application.port.out;

import kr.echoturtle.monolithicapp.iot.domain.TrashDetection;

/**
 * 쓰레기 검출 도메인 저장 Port — 도메인 계층이 인프라에 의존하지 않도록 인터페이스로 격리한다.
 *
 * @since 2026-05
 */
public interface TrashDetectionRepository {

    /**
     * 쓰레기 검출 도메인 엔티티를 저장한다.
     *
     * <p>{@code trash_id} UNIQUE constraint 위반 시 {@code DataIntegrityViolationException} 이
     * 발생하며 호출부에서 dedup 처리를 담당한다.</p>
     *
     * @param trashDetection 저장할 도메인 엔티티
     * @since 2026-05
     */
    void save(TrashDetection trashDetection);
}
