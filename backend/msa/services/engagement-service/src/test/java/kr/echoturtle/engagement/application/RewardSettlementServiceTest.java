package kr.echoturtle.engagement.application;

import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.domain.RaidType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * RewardSettlementService 단위 테스트 — AFTER_COMMIT listener 의 helper 위임 흐름과
 * 예외 차단 동작을 검증한다.
 *
 * <p>실제 정산 비즈니스 로직 ({@link HostBonusSettlementCommand#settle}) 의 동작은
 * {@code HostBonusSettlementCommandTest} 가 별도로 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RewardSettlementService 단위 테스트")
class RewardSettlementServiceTest {

    @Mock
    HostBonusSettlementCommand hostBonusSettlementCommand;

    @InjectMocks
    RewardSettlementService rewardSettlementService;

    private static final UUID RAID_ID = UUID.randomUUID();

    private static RaidCompletedEvent event() {
        return new RaidCompletedEvent(
                RAID_ID,
                RaidType.CITIZEN,
                OffsetDateTime.now(ZoneOffset.UTC),
                List.of());
    }

    @Test
    @DisplayName("이벤트 수신 시 helper command 에 정산을 위임한다")
    void onRaidCompleted_delegatesToHelper() {
        final RaidCompletedEvent ev = event();

        rewardSettlementService.onRaidCompleted(ev);

        verify(hostBonusSettlementCommand).settle(ev);
    }

    @Test
    @DisplayName("helper 에서 RuntimeException 발생해도 listener 는 외부에 전파하지 않는다 — raid 완료 API 5xx 방지")
    void onRaidCompleted_swallowsRuntimeException() {
        final RaidCompletedEvent ev = event();
        doThrow(new RuntimeException("settlement boom"))
                .when(hostBonusSettlementCommand).settle(ev);

        assertThatCode(() -> rewardSettlementService.onRaidCompleted(ev))
                .doesNotThrowAnyException();
        verify(hostBonusSettlementCommand).settle(ev);
    }
}
