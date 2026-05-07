package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import kr.echoturtle.monolithicapp.notification.event.NotificationCreatedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;

/**
 * WebPushSender 단위 테스트.
 *
 * <p>응답 코드별 처리 정책 및 payload 크기 제한 검증에 집중한다.</p>
 */
@ExtendWith(MockitoExtension.class)
class WebPushSenderTest {

    private static final UUID SUBSCRIPTION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID NOTIFICATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final Duration LATENCY = Duration.ofMillis(100);

    @Mock
    private WebPushClient client;

    @Mock
    private WebPushPayloadBuilder payloadBuilder;

    @Mock
    private WebPushFailureTracker failureTracker;

    @Mock
    private WebPushMetrics metrics;

    @Mock
    private WebPushProperties properties;

    @Mock
    private WebPushProperties.Sender sender;

    private WebPushSender webPushSender;
    private PushSubscription subscription;
    private NotificationCreatedEvent event;
    private byte[] normalPayload;

    @BeforeEach
    void setUp() {
        this.webPushSender = new WebPushSender(
                this.client, this.payloadBuilder, this.failureTracker, this.metrics, this.properties);

        this.subscription = PushSubscription.create(
                SUBSCRIPTION_ID,
                UUID.randomUUID(),
                "https://fcm.googleapis.com/fcm/send/abc",
                "p256dhkey",
                "authsecret",
                null,
                OffsetDateTime.now()
        );

        this.event = new NotificationCreatedEvent(
                NOTIFICATION_ID,
                UUID.randomUUID(),
                "RAID_END",
                "레이드 종료",
                "획득 포인트: 100P",
                "/raids/abc/result",
                null,
                OffsetDateTime.now(),
                "dedup-key-1",
                "trace-1"
        );

        this.normalPayload = new byte[500];

        lenient().when(this.properties.sender()).thenReturn(this.sender);
        lenient().when(this.sender.ttlSeconds()).thenReturn(86400);
    }

    @Nested
    @DisplayName("성공 응답 처리")
    class SuccessHandling {

        @Test
        @DisplayName("201 응답 시 success metric 과 failure_count reset 을 호출한다")
        void handle201() {
            given(payloadBuilder.build(event)).willReturn(normalPayload);
            given(payloadBuilder.isOverLimit(normalPayload)).willReturn(false);
            given(client.send(subscription, normalPayload, 86400))
                    .willReturn(new WebPushSendResult(201, "Created", LATENCY));

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("success", LATENCY);
            then(failureTracker).should().recordSuccess(SUBSCRIPTION_ID);
        }

        @Test
        @DisplayName("202 응답 시 success metric 과 failure_count reset 을 호출한다")
        void handle202() {
            given(payloadBuilder.build(event)).willReturn(normalPayload);
            given(payloadBuilder.isOverLimit(normalPayload)).willReturn(false);
            given(client.send(subscription, normalPayload, 86400))
                    .willReturn(new WebPushSendResult(202, "Accepted", LATENCY));

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("success", LATENCY);
            then(failureTracker).should().recordSuccess(SUBSCRIPTION_ID);
        }
    }

    @Nested
    @DisplayName("영구 실패 응답 처리")
    class PermanentGoneHandling {

        @Test
        @DisplayName("404 응답 시 permanent gone metric 과 soft delete 를 호출한다")
        void handle404() {
            given(payloadBuilder.build(event)).willReturn(normalPayload);
            given(payloadBuilder.isOverLimit(normalPayload)).willReturn(false);
            given(client.send(subscription, normalPayload, 86400))
                    .willReturn(new WebPushSendResult(404, "Not Found", LATENCY));

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("404", LATENCY);
            then(failureTracker).should().recordPermanentGone(SUBSCRIPTION_ID);
            then(failureTracker).should(never()).recordTransientFailure(any());
        }

        @Test
        @DisplayName("410 응답 시 permanent gone metric 과 soft delete 를 호출한다")
        void handle410() {
            given(payloadBuilder.build(event)).willReturn(normalPayload);
            given(payloadBuilder.isOverLimit(normalPayload)).willReturn(false);
            given(client.send(subscription, normalPayload, 86400))
                    .willReturn(new WebPushSendResult(410, "Gone", LATENCY));

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("410", LATENCY);
            then(failureTracker).should().recordPermanentGone(SUBSCRIPTION_ID);
        }
    }

    @Nested
    @DisplayName("일시 실패 응답 처리")
    class TransientFailureHandling {

        @Test
        @DisplayName("429 응답 시 429 metric 과 failure_count++ 를 호출한다")
        void handle429() {
            given(payloadBuilder.build(event)).willReturn(normalPayload);
            given(payloadBuilder.isOverLimit(normalPayload)).willReturn(false);
            given(client.send(subscription, normalPayload, 86400))
                    .willReturn(new WebPushSendResult(429, "Too Many Requests", LATENCY));

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("429", LATENCY);
            then(failureTracker).should().recordTransientFailure(SUBSCRIPTION_ID);
            then(failureTracker).should(never()).recordPermanentGone(any());
        }

        @Test
        @DisplayName("500 응답 시 5xx metric 과 failure_count++ 를 호출한다")
        void handle5xx() {
            given(payloadBuilder.build(event)).willReturn(normalPayload);
            given(payloadBuilder.isOverLimit(normalPayload)).willReturn(false);
            given(client.send(subscription, normalPayload, 86400))
                    .willReturn(new WebPushSendResult(503, "Service Unavailable", LATENCY));

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("5xx", LATENCY);
            then(failureTracker).should().recordTransientFailure(SUBSCRIPTION_ID);
        }
    }

    @Nested
    @DisplayName("payload 크기 제한")
    class PayloadLimitHandling {

        @Test
        @DisplayName("3993 bytes 초과 payload 는 발송하지 않고 payload_too_large metric 만 기록한다")
        void oversizedPayloadSkipsSend() {
            final byte[] oversizedPayload = new byte[4000];
            given(payloadBuilder.build(event)).willReturn(oversizedPayload);
            given(payloadBuilder.isOverLimit(oversizedPayload)).willReturn(true);

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("payload_too_large", Duration.ZERO);
            then(client).should(never()).send(any(), any(), anyInt());
            then(failureTracker).should(never()).recordPermanentGone(any());
            then(failureTracker).should(never()).recordTransientFailure(any());
        }
    }

    @Nested
    @DisplayName("기타 4xx 응답 처리")
    class Other4xxHandling {

        @Test
        @DisplayName("400 응답 시 4xx metric 을 기록하고 재시도하지 않는다")
        void handle400() {
            given(payloadBuilder.build(event)).willReturn(normalPayload);
            given(payloadBuilder.isOverLimit(normalPayload)).willReturn(false);
            given(client.send(subscription, normalPayload, 86400))
                    .willReturn(new WebPushSendResult(400, "Bad Request", LATENCY));

            webPushSender.send(event, subscription);

            then(metrics).should().recordSend("4xx", LATENCY);
            then(failureTracker).should(never()).recordPermanentGone(any());
            then(failureTracker).should(never()).recordTransientFailure(any());
        }
    }
}
