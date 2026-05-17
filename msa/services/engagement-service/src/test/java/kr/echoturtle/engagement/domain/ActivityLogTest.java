package kr.echoturtle.engagement.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ActivityLog 도메인 엔티티 팩토리 메서드 단위 테스트.
 *
 * <p>Happy 5 / Edge 3 / Negative 2 = 10 케이스 구성.</p>
 *
 * @since 2026-05-17
 */
@DisplayName("ActivityLog 도메인 단위 테스트")
class ActivityLogTest {

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 팩토리 메서드 정상 생성")
    class HappyPath {

        @Test
        @DisplayName("ofRaidJoined 생성 시 type=RAID_JOINED + payload raidId 포함")
        void ofRaidJoined_typeAndPayload() {
            final UUID id = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final ActivityLog log = ActivityLog.ofRaidJoined(id, userId, raidId);

            assertThat(log.getId()).isEqualTo(id);
            assertThat(log.getUserId()).isEqualTo(userId);
            assertThat(log.getType()).isEqualTo(ActivityLogType.RAID_JOINED);
            assertThat(log.getPayload().get("raidId").asText()).isEqualTo(raidId.toString());
            assertThat(log.getCreatedAt()).isNotNull();
        }

        @Test
        @DisplayName("ofRaidVerified 생성 시 type=RAID_VERIFIED")
        void ofRaidVerified_typeCorrect() {
            final ActivityLog log = ActivityLog.ofRaidVerified(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            assertThat(log.getType()).isEqualTo(ActivityLogType.RAID_VERIFIED);
        }

        @Test
        @DisplayName("ofRaidCompleted 생성 시 type=RAID_COMPLETED + pointsEarned 포함")
        void ofRaidCompleted_typeAndPointsEarned() {
            final UUID raidId = UUID.randomUUID();
            final ActivityLog log = ActivityLog.ofRaidCompleted(
                    UUID.randomUUID(), UUID.randomUUID(), raidId, 150);

            assertThat(log.getType()).isEqualTo(ActivityLogType.RAID_COMPLETED);
            assertThat(log.getPayload().get("pointsEarned").asInt()).isEqualTo(150);
            assertThat(log.getPayload().get("raidId").asText()).isEqualTo(raidId.toString());
        }

        @Test
        @DisplayName("ofBadgeEarned 생성 시 type=BADGE_EARNED + badgeCode 포함")
        void ofBadgeEarned_typeAndBadgeCode() {
            final UUID badgeId = UUID.randomUUID();
            final ActivityLog log = ActivityLog.ofBadgeEarned(
                    UUID.randomUUID(), UUID.randomUUID(), badgeId, "PICKUP_MASTER");

            assertThat(log.getType()).isEqualTo(ActivityLogType.BADGE_EARNED);
            assertThat(log.getPayload().get("badgeId").asText()).isEqualTo(badgeId.toString());
            assertThat(log.getPayload().get("badgeCode").asText()).isEqualTo("PICKUP_MASTER");
        }

        @Test
        @DisplayName("각 팩토리 메서드로 생성 시 createdAt 이 null 이 아니다")
        void createdAt_isNotNull() {
            final ActivityLog log = ActivityLog.ofRaidJoined(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            assertThat(log.getCreatedAt()).isNotNull();
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("ofRaidCompleted points=0 → payload pointsEarned=0")
        void ofRaidCompleted_zeroPoints_payloadContainsZero() {
            final ActivityLog log = ActivityLog.ofRaidCompleted(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 0);

            assertThat(log.getPayload().get("pointsEarned").asInt()).isEqualTo(0);
        }

        @Test
        @DisplayName("payload 는 null 이 아닌 ObjectNode 이다")
        void payload_isNotNull() {
            final ActivityLog log = ActivityLog.ofRaidJoined(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

            assertThat(log.getPayload()).isNotNull();
        }

        @Test
        @DisplayName("서로 다른 팩토리 메서드로 생성한 인스턴스는 다른 type 을 가진다")
        void differentFactoryMethods_differentTypes() {
            final UUID id1 = UUID.randomUUID();
            final UUID id2 = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();

            final ActivityLog joined = ActivityLog.ofRaidJoined(id1, userId, raidId);
            final ActivityLog verified = ActivityLog.ofRaidVerified(id2, userId, raidId);

            assertThat(joined.getType()).isNotEqualTo(verified.getType());
        }
    }

    // ─── Negative Case ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("ofRaidCompleted 음수 포인트 → payload 에 음수 그대로 저장 (도메인 규칙 없음)")
        void ofRaidCompleted_negativePoints_storedAsIs() {
            final ActivityLog log = ActivityLog.ofRaidCompleted(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), -10);

            assertThat(log.getPayload().get("pointsEarned").asInt()).isEqualTo(-10);
        }

        @Test
        @DisplayName("ofBadgeEarned 빈 badgeCode → payload badgeCode 빈 문자열")
        void ofBadgeEarned_emptyCode_storedAsEmpty() {
            final ActivityLog log = ActivityLog.ofBadgeEarned(
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "");

            assertThat(log.getPayload().get("badgeCode").asText()).isEmpty();
        }
    }
}
