package kr.echoturtle.home.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 홈 활성 화면 composite 응답 DTO.
 *
 * <p>monolithic-app 의 {@code HomeActiveResponse} 와 1:1 필드 parity 를 유지한다.
 * home-service 는 downstream service 를 조합하여 이 응답을 생성한다.</p>
 *
 * @param hasActiveRaid   활성 공식 레이드 존재 여부
 * @param todayStats      오늘 수거/참여 요약
 * @param cumulativeStats 공식 플로깅 기준 누적 통계
 * @param activeRaid      활성 공식 레이드 요약 (없으면 null)
 * @param robots          활성 로봇 위치 요약 목록
 * @param mottoMessage    홈 화면 문구 (engagement-service 미구현 — 빈 문자열)
 * @since 2026-05-18
 */
public record HomeActiveResponse(
        boolean hasActiveRaid,
        TodayStats todayStats,
        CumulativeStats cumulativeStats,
        ActiveRaidSummary activeRaid,
        List<RobotSummary> robots,
        String mottoMessage
) {

    /**
     * 오늘의 수거·참여 통계 요약.
     *
     * @param totalCollected    오늘 총 수거 건수
     * @param totalParticipants 오늘 활성 참여자 수
     * @since 2026-05-18
     */
    public record TodayStats(long totalCollected, long totalParticipants) {
    }

    /**
     * 공식 플로깅 기준 누적 통계 요약.
     *
     * @param officialCollectedCount    공식 플로깅에 연결된 누적 수거 건수
     * @param officialParticipantCount  OFFICIAL 레이드 누적 참여자 수 (CANCELLED 제외)
     * @since 2026-05-18
     */
    public record CumulativeStats(long officialCollectedCount, long officialParticipantCount) {
    }

    /**
     * 장소 좌표 정보.
     *
     * <p>{@code name}은 레이드 장소에만 존재하며, 로봇 위치에는 null 일 수 있다.</p>
     *
     * @param name 장소명 (없으면 null)
     * @param lat  위도 (WGS84)
     * @param lng  경도 (WGS84)
     * @since 2026-05-18
     */
    public record Location(String name, Double lat, Double lng) {
    }

    /**
     * 활성 공식 레이드 요약.
     *
     * @param raidId               레이드 UUID
     * @param type                 레이드 유형 (예: OFFICIAL)
     * @param title                레이드 제목
     * @param location             장소 좌표 정보
     * @param capacity             정원
     * @param verifiedParticipants 현재 활성 참여자 수
     * @param startAt              시작 시각
     * @param endAt                종료 시각
     * @since 2026-05-18
     */
    public record ActiveRaidSummary(
            UUID raidId,
            String type,
            String title,
            Location location,
            Integer capacity,
            long verifiedParticipants,
            OffsetDateTime startAt,
            OffsetDateTime endAt
    ) {
    }

    /**
     * 활성 로봇 위치 요약.
     *
     * @param robotCode 로봇 식별 코드
     * @param name      로봇 표시명
     * @param location  현재 위치 좌표 (name 은 null)
     * @since 2026-05-18
     */
    public record RobotSummary(String robotCode, String name, Location location) {
    }
}
