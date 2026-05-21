package kr.echoturtle.monolithicapp.notification.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import kr.echoturtle.monolithicapp._support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.fail;

class NotificationMetricDenyListTest extends AbstractIntegrationTest {

    private static final String NOTIFICATION_METRIC_PREFIX = "notification.";

    /**
     * cardinality 폭발과 PII 노출을 유발하는 라벨 키 목록.
     *
     * <p>알림 metric 에 userId, notificationId, endpoint, subscriptionId, raidId 가
     * 라벨 키로 등장하면 시계열 수가 무제한으로 증가하고 개인 식별 정보가 노출된다.</p>
     */
    private static final Set<String> DENY_LIST = Set.of(
            "userId",
            "notificationId",
            "endpoint",
            "subscriptionId",
            "raidId"
    );

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    @DisplayName("notification prefix 메트릭의 라벨 키에 고카디널리티·PII 식별자가 없다")
    void notificationMetrics_doNotContainDenyListedLabelKeys() {
        // given: notification prefix 로 시작하는 모든 meter
        final List<io.micrometer.core.instrument.Meter> notificationMeters =
                meterRegistry.getMeters().stream()
                        .filter(meter -> meter.getId().getName().startsWith(NOTIFICATION_METRIC_PREFIX))
                        .toList();

        // when + then: 각 meter 의 태그 키가 deny list 와 교집합이 없어야 한다
        for (final io.micrometer.core.instrument.Meter meter : notificationMeters) {
            final Set<String> tagKeys = meter.getId().getTags().stream()
                    .map(Tag::getKey)
                    .collect(Collectors.toSet());

            final Set<String> violations = tagKeys.stream()
                    .filter(DENY_LIST::contains)
                    .collect(Collectors.toSet());

            if (!violations.isEmpty()) {
                fail(String.format(
                        "metric label deny-list violated: meter '%s' has forbidden key(s) %s",
                        meter.getId().getName(),
                        violations
                ));
            }
        }
    }
}
