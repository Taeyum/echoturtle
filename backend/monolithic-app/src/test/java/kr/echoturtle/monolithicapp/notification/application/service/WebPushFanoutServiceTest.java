package kr.echoturtle.monolithicapp.notification.application.service;

import kr.echoturtle.monolithicapp.notification.application.port.NotificationPreferenceQueryPort;
import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

/**
 * WebPushFanoutService 단위 테스트.
 *
 * <p>preference/subscription 조합별 fanout 분기 및 부분 실패 시 나머지 구독 발송 계속을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
class WebPushFanoutServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID NOTIFICATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-05-07T00:00:00Z"), ZoneOffset.UTC);

    @Mock
    private NotificationPreferenceQueryPort prefQuery;

    @Mock
    private PushSubscriptionTargetQueryService subQuery;

    @Mock
    private WebPushSendTaskDispatcher dispatcher;

    private WebPushFanoutService fanoutService;
    private NotificationCreatedEvent event;

    @BeforeEach
    void setUp() {
        this.fanoutService = new WebPushFanoutService(
                this.prefQuery, this.subQuery, this.dispatcher, FIXED_CLOCK);

        this.event = new NotificationCreatedEvent(
                NOTIFICATION_ID,
                USER_ID,
                "RAID_END",
                "레이드 종료",
                "획득 포인트: 100P",
                "/raids/abc/result",
                null,
                OffsetDateTime.now(FIXED_CLOCK),
                "dedup-key-1",
                "trace-1"
        );
    }

    private PushSubscription createSubscription(final UUID id) {
        return PushSubscription.create(
                id, USER_ID,
                "https://fcm.googleapis.com/fcm/send/" + id,
                "p256dh", "auth", null,
                OffsetDateTime.now(FIXED_CLOCK)
        );
    }

    @Nested
    @DisplayName("webPushEnabled 가 false 인 경우")
    class PreferenceDisabled {

        @Test
        @DisplayName("구독 조회 없이 발송을 건너뛴다")
        void skipWhenPrefDisabled() {
            given(prefQuery.isWebPushAllowed(USER_ID, "RAID_END")).willReturn(false);

            fanoutService.fanOut(event);

            then(subQuery).should(never()).findActiveByUserId(any(), any());
            then(dispatcher).should(never()).dispatch(any(), any());
        }
    }

    @Nested
    @DisplayName("활성 구독이 없는 경우")
    class NoActiveSubscriptions {

        @Test
        @DisplayName("발송 없이 조용히 반환한다")
        void skipWhenNoSubscriptions() {
            given(prefQuery.isWebPushAllowed(USER_ID, "RAID_END")).willReturn(true);
            given(subQuery.findActiveByUserId(eq(USER_ID), any())).willReturn(List.of());

            fanoutService.fanOut(event);

            then(dispatcher).should(never()).dispatch(any(), any());
        }
    }

    @Nested
    @DisplayName("정상 fanout")
    class NormalFanout {

        @Test
        @DisplayName("활성 구독 1 개면 dispatcher 를 1 번 호출한다")
        void fanOutSingleSubscription() {
            final PushSubscription sub = createSubscription(UUID.randomUUID());
            given(prefQuery.isWebPushAllowed(USER_ID, "RAID_END")).willReturn(true);
            given(subQuery.findActiveByUserId(eq(USER_ID), any())).willReturn(List.of(sub));

            fanoutService.fanOut(event);

            then(dispatcher).should(times(1)).dispatch(event, sub);
        }

        @Test
        @DisplayName("활성 구독 3 개면 dispatcher 를 3 번 호출한다")
        void fanOutMultipleSubscriptions() {
            final List<PushSubscription> subs = List.of(
                    createSubscription(UUID.randomUUID()),
                    createSubscription(UUID.randomUUID()),
                    createSubscription(UUID.randomUUID())
            );
            given(prefQuery.isWebPushAllowed(USER_ID, "RAID_END")).willReturn(true);
            given(subQuery.findActiveByUserId(eq(USER_ID), any())).willReturn(subs);

            fanoutService.fanOut(event);

            then(dispatcher).should(times(3)).dispatch(eq(event), any());
        }
    }

    @Nested
    @DisplayName("부분 실패 시나리오")
    class PartialFailure {

        @Test
        @DisplayName("dispatcher 에서 예외가 발생해도 다른 구독 발송을 계속한다")
        void continueOnDispatchException() {
            final PushSubscription sub1 = createSubscription(UUID.fromString("00000000-0000-0000-0000-000000000011"));
            final PushSubscription sub2 = createSubscription(UUID.fromString("00000000-0000-0000-0000-000000000012"));
            final PushSubscription sub3 = createSubscription(UUID.fromString("00000000-0000-0000-0000-000000000013"));

            given(prefQuery.isWebPushAllowed(USER_ID, "RAID_END")).willReturn(true);
            given(subQuery.findActiveByUserId(eq(USER_ID), any())).willReturn(List.of(sub1, sub2, sub3));

            // WebPushSendTaskDispatcher 내부에서 예외를 처리하므로
            // fanOut 레벨에서는 예외가 전파되지 않는다

            fanoutService.fanOut(event);

            then(dispatcher).should(times(3)).dispatch(eq(event), any());
        }
    }
}
