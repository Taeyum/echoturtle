package kr.echoturtle.monolithicapp.notification.infrastructure.webpush;

import kr.echoturtle.monolithicapp.notification.infrastructure.persistence.PushSubscriptionJpaRepository;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

/**
 * WebPushFailureTracker 단위 테스트.
 *
 * <p>각 발송 결과 분류별 repository 호출 위임을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
class WebPushFailureTrackerTest {

    private static final UUID SUBSCRIPTION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final int DEFAULT_THRESHOLD = 5;
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-05-07T00:00:00Z"), ZoneOffset.UTC);

    @Mock
    private PushSubscriptionJpaRepository repository;

    @Mock
    private WebPushProperties properties;

    @Mock
    private WebPushProperties.Sender sender;

    private WebPushFailureTracker tracker;

    @BeforeEach
    void setUp() {
        this.tracker = new WebPushFailureTracker(this.repository, this.properties, FIXED_CLOCK);
    }

    @Nested
    @DisplayName("성공 기록")
    class RecordSuccess {

        @Test
        @DisplayName("201/202 성공 시 resetFailure 를 호출한다")
        void callsResetFailure() {
            given(repository.resetFailure(eq(SUBSCRIPTION_ID), any(OffsetDateTime.class))).willReturn(1);

            tracker.recordSuccess(SUBSCRIPTION_ID);

            then(repository).should().resetFailure(eq(SUBSCRIPTION_ID), any(OffsetDateTime.class));
        }
    }

    @Nested
    @DisplayName("영구 삭제 기록")
    class RecordPermanentGone {

        @Test
        @DisplayName("404/410 수신 시 markDisabledById 를 호출한다")
        void callsMarkDisabledById() {
            given(repository.markDisabledById(eq(SUBSCRIPTION_ID), any(OffsetDateTime.class))).willReturn(1);

            tracker.recordPermanentGone(SUBSCRIPTION_ID);

            then(repository).should().markDisabledById(eq(SUBSCRIPTION_ID), any(OffsetDateTime.class));
        }
    }

    @Nested
    @DisplayName("일시 실패 기록")
    class RecordTransientFailure {

        @Test
        @DisplayName("429/5xx 수신 시 incrementFailureAndDisableIfThreshold 를 호출한다")
        void callsIncrementFailure() {
            given(properties.sender()).willReturn(sender);
            given(sender.failureThreshold()).willReturn(DEFAULT_THRESHOLD);
            given(repository.incrementFailureAndDisableIfThreshold(
                    eq(SUBSCRIPTION_ID), any(OffsetDateTime.class), eq(DEFAULT_THRESHOLD))).willReturn(1);

            tracker.recordTransientFailure(SUBSCRIPTION_ID);

            then(repository).should().incrementFailureAndDisableIfThreshold(
                    eq(SUBSCRIPTION_ID), any(OffsetDateTime.class), eq(DEFAULT_THRESHOLD));
        }

        @Test
        @DisplayName("sender 설정 누락 시 기본 임계치 5 를 사용한다")
        void usesDefaultThresholdWhenSenderNull() {
            given(properties.sender()).willReturn(null);
            given(repository.incrementFailureAndDisableIfThreshold(
                    eq(SUBSCRIPTION_ID), any(OffsetDateTime.class), eq(5))).willReturn(1);

            tracker.recordTransientFailure(SUBSCRIPTION_ID);

            then(repository).should().incrementFailureAndDisableIfThreshold(
                    eq(SUBSCRIPTION_ID), any(OffsetDateTime.class), eq(5));
        }
    }
}
