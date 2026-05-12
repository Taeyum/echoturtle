package kr.echoturtle.monolithicapp.engagement.application.port.in;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

/**
 * 레이드 쓰레기 탐지 실시간 스트림 구독 Inbound Port.
 *
 * <p>ticket 인증과 raidId 일치 검증은 호출자(Controller)에서 완료된 후 이 UseCase를 호출한다.
 * 본 UseCase는 참여자 권한 확인({@code RaidAccessAuthorizer}), emitter 생성,
 * {@code EmitterRegistry} 등록, 콜백 설정까지를 담당한다.</p>
 *
 * <p>반환된 {@link SseEmitter}는 Spring MVC가 text/event-stream 응답으로 wrapping하며,
 * 연결 해제 시 자동으로 {@code EmitterRegistry}에서 제거된다.</p>
 *
 * @since 2026-05
 */
public interface SubscribeRaidTrashStreamUseCase {

    /**
     * 레이드 쓰레기 탐지 스트림에 구독하고 SSE 이미터를 반환한다.
     *
     * <p>ticket 소비 및 raidId 일치 검증은 호출자 책임이다.
     * 본 메서드는 참여 권한 확인 후 emitter를 생성하고 레지스트리에 등록한다.
     * lastEventId는 Story 04 재연결 재생에서 사용하며, 현재는 placeholder로 수신만 한다.</p>
     *
     * @param userId      연결 소유자 사용자 ID — ticket payload에서 추출한 검증된 값 (null 불가)
     * @param raidId      구독 대상 레이드 ID (null 불가)
     * @param lastEventId 재연결 시 마지막 수신 이벤트 ID (nullable — 최초 연결 시 null)
     * @return 연결된 {@link SseEmitter} — Spring MVC가 text/event-stream으로 응답 처리
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException
     *         userId가 raidId 레이드의 참여자가 아닌 경우 (RAID_ACCESS_DENIED)
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
     * @since 2026-05
     */
    SseEmitter subscribe(UUID userId, UUID raidId, String lastEventId);
}
