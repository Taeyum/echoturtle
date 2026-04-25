package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.RankingWeeklySnapshot;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import kr.echoturtle.monolithicapp.engagement.dto.WeeklyRankingResponse;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RankingWeeklySnapshotRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.TurtleRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class RankingServiceTest {

    @Mock
    private RankingWeeklySnapshotRepository rankingRepository;

    @Mock
    private TurtleRepository turtleRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private RankingService rankingService;

    @Test
    @DisplayName("주간 랭킹 사용자 이름은 배치 조회로 조합한다")
    void getWeekly_usesBatchUserLookup() {
        final LocalDate weekStart = LocalDate.of(2026, 4, 20);
        final UUID userId = UUID.randomUUID();
        final RankingWeeklySnapshot snapshot = RankingWeeklySnapshot.builder()
                .weekStart(weekStart)
                .userId(userId)
                .rank(1)
                .points(120)
                .build();
        given(this.rankingRepository.findByWeekStartOrderByPointsDescRankAsc(any(), any()))
                .willReturn(List.of(snapshot));
        given(this.userService.findByIdIn(List.of(userId))).willReturn(Map.of(
                userId,
                new UserResponse(userId, "REGISTERED", "USER", null, "u@example.com",
                        "랭커", null, null, null, null)  // nickname = "랭커"
        ));

        final WeeklyRankingResponse response = this.rankingService.getWeekly(weekStart, 100);

        assertThat(response.entries()).hasSize(1);
        assertThat(response.entries().get(0).nickname()).isEqualTo("랭커");
        then(this.userService).should(never()).findById(any());
    }

    @Test
    @DisplayName("스냅샷 갱신은 전체 Turtle 로드 대신 제한 조회를 사용한다")
    void refreshWeeklySnapshot_usesLimitedTopQuery() {
        final LocalDate weekStart = LocalDate.of(2026, 4, 20);
        final Turtle turtle = mock(Turtle.class);
        given(turtle.getUserId()).willReturn(UUID.randomUUID());
        given(turtle.getTotalPoints()).willReturn(100);
        given(this.rankingRepository.deleteByWeekStart(weekStart)).willReturn(0);
        given(this.turtleRepository.findByOrderByTotalPointsDesc(any(Pageable.class)))
                .willReturn(List.of(turtle));

        this.rankingService.refreshWeeklySnapshot(weekStart, weekStart.plusDays(6));

        then(this.turtleRepository).should().findByOrderByTotalPointsDesc(any(Pageable.class));
        then(this.turtleRepository).should(never()).findAll();
        then(this.rankingRepository).should().saveAll(any());
    }
}
