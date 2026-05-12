package kr.echoturtle.monolithicapp.engagement.application.port.out;

import java.util.UUID;

/**
 * 레이드 구독 권한을 검증하는 Outbound Port.
 *
 * <p>SSE 스트림 구독 요청자가 해당 레이드의 참여자인지 확인한다.
 * ticket 인증 완료 후 서비스 계층이 본 port를 통해 도메인 권한을 위임한다.</p>
 *
 * @since 2026-05
 */
public interface RaidAccessAuthorizer {

    /**
     * userId가 raidId 레이드의 구독 권한을 보유하는지 검증한다.
     *
     * <p>레이드 참여자(APPLIED/VERIFIED/COMPLETED 상태 무관)인 경우 통과,
     * 참여 이력이 없으면 {@code BusinessException(RAID_ACCESS_DENIED)}를 던진다.</p>
     *
     * @param userId 검증 대상 사용자 ID (null 불가)
     * @param raidId 구독 대상 레이드 ID (null 불가)
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException
     *         userId가 raidId 레이드의 참여자가 아닌 경우 (RAID_ACCESS_DENIED)
     * @since 2026-05
     */
    void assertCanSubscribe(UUID userId, UUID raidId);
}
