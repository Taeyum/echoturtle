package kr.echoturtle.notification.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.notification.common.InvalidNotificationQueryParameterException;
import kr.echoturtle.notification.domain.NotificationPreference;
import kr.echoturtle.notification.infrastructure.persistence.NotificationPreferenceJpaRepository;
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
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;

/**
 * NotificationPreferenceService 단위 테스트.
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationPreferenceService 단위 테스트")
class NotificationPreferenceServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-05-17T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private static final OffsetDateTime NOW_ODT = OffsetDateTime.ofInstant(FIXED_NOW, ZoneOffset.UTC);

    @Mock
    private NotificationPreferenceJpaRepository preferenceJpaRepository;

    @Mock
    private UuidV7Generator uuidV7Generator;

    private NotificationPreferenceService service;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        this.service = new NotificationPreferenceService(
                this.preferenceJpaRepository,
                this.uuidV7Generator,
                FIXED_CLOCK
        );
    }

    private NotificationPreference defaultPref() {
        return NotificationPreference.defaults(UUID.randomUUID(), UUID.randomUUID(), NOW_ODT);
    }

    @Nested
    @DisplayName("buildCommand 메서드")
    class BuildCommand {

        @Test
        @DisplayName("Happy: 유효한 boolean 필드 맵이면 커맨드를 반환한다")
        void buildCommand_validFields_returnsCommand() throws Exception {
            // given
            final JsonNode trueNode = objectMapper.readTree("true");
            final JsonNode falseNode = objectMapper.readTree("false");
            final Map<String, JsonNode> fields = Map.of(
                    "marketingEnabled", falseNode,
                    "raidNotificationEnabled", trueNode
            );

            // when
            final NotificationPreferencePatchCommand cmd = service.buildCommand(fields);

            // then
            assertThat(cmd.marketingEnabled()).isFalse();
            assertThat(cmd.raidNotificationEnabled()).isTrue();
            assertThat(cmd.pickupNotificationEnabled()).isNull(); // 미포함 필드는 null
        }

        @Test
        @DisplayName("Happy: 빈 맵이면 모든 필드가 null 인 커맨드를 반환한다")
        void buildCommand_emptyFields_allNullCommand() {
            // when
            final NotificationPreferencePatchCommand cmd = service.buildCommand(Collections.emptyMap());

            // then
            assertThat(cmd.raidNotificationEnabled()).isNull();
            assertThat(cmd.marketingEnabled()).isNull();
        }

        @Test
        @DisplayName("Edge: 지원하는 6개 필드 모두 포함해도 정상 동작한다")
        void buildCommand_allSixFields_succeeds() throws Exception {
            // given
            final JsonNode t = objectMapper.readTree("true");
            final JsonNode f = objectMapper.readTree("false");
            final Map<String, JsonNode> fields = Map.of(
                    "raidNotificationEnabled", t,
                    "pickupNotificationEnabled", f,
                    "reportNotificationEnabled", t,
                    "systemNotificationEnabled", f,
                    "marketingEnabled", t,
                    "pushNotificationEnabled", f
            );

            // when
            final NotificationPreferencePatchCommand cmd = service.buildCommand(fields);

            // then
            assertThat(cmd.raidNotificationEnabled()).isTrue();
            assertThat(cmd.pickupNotificationEnabled()).isFalse();
        }

        @Test
        @DisplayName("Negative: 화이트리스트에 없는 키이면 400 예외를 던진다")
        void buildCommand_unknownKey_throwsException() throws Exception {
            // given
            final JsonNode trueNode = objectMapper.readTree("true");
            final Map<String, JsonNode> fields = Map.of("invalidField", trueNode);

            // when & then
            assertThatThrownBy(() -> service.buildCommand(fields))
                    .isInstanceOf(InvalidNotificationQueryParameterException.class);
        }

        @Test
        @DisplayName("Negative: boolean 이 아닌 값이면 400 예외를 던진다")
        void buildCommand_nonBooleanValue_throwsException() throws Exception {
            // given
            final JsonNode stringNode = objectMapper.readTree("\"yes\"");
            final Map<String, JsonNode> fields = Map.of("marketingEnabled", stringNode);

            // when & then
            assertThatThrownBy(() -> service.buildCommand(fields))
                    .isInstanceOf(InvalidNotificationQueryParameterException.class);
        }

        @Test
        @DisplayName("Negative: null 값이면 400 예외를 던진다")
        void buildCommand_nullValue_throwsException() throws Exception {
            // given
            final JsonNode nullNode = objectMapper.readTree("null");
            final Map<String, JsonNode> fields = Map.of("marketingEnabled", nullNode);

            // when & then
            assertThatThrownBy(() -> service.buildCommand(fields))
                    .isInstanceOf(InvalidNotificationQueryParameterException.class);
        }
    }

    @Nested
    @DisplayName("getOrCreate 메서드")
    class GetOrCreate {

        @Test
        @DisplayName("Happy: row 가 존재하면 기존 row 를 반환한다")
        void getOrCreate_existingRow_returnsView() {
            // given
            final UUID userId = UUID.randomUUID();
            final NotificationPreference pref = NotificationPreference.defaults(
                    UUID.randomUUID(), userId, NOW_ODT);
            given(uuidV7Generator.next()).willReturn(UUID.randomUUID());
            doNothing().when(preferenceJpaRepository).insertDefaultIfAbsent(any(), any(), any(), any());
            given(preferenceJpaRepository.findByUserId(userId)).willReturn(Optional.of(pref));

            // when
            final NotificationPreferenceView view = service.getOrCreate(userId);

            // then
            assertThat(view.userId()).isEqualTo(userId);
            assertThat(view.raidNotificationEnabled()).isTrue();
        }

        @Test
        @DisplayName("Negative: userId 가 null 이면 NPE 를 던진다")
        void getOrCreate_nullUserId_throwsNpe() {
            assertThatThrownBy(() -> service.getOrCreate(null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
