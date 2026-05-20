package kr.echoturtle.engagement.application.query;

import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.Raid;

/**
 * 내 참여 이력 조회 결과의 application-layer projection.
 *
 * <p>application 이 api.dto 를 직접 반환하지 않도록 도메인 객체 + 산출값을 묶어
 * controller mapper 에 전달한다. controller 가 byte-equal 응답 DTO 로 wire 한다.</p>
 *
 * @param participation 참여 도메인 엔티티
 * @param raid          raid 도메인 엔티티 (nullable — fallback 분기용)
 * @param earnedPoints  적립 포인트 (GUEST → null, REGISTERED → sum 또는 0)
 * @param description   BR-RAID-007 정책에 따라 자동 분기된 설명
 * @since 2026-05-20
 */
public record MyParticipationView(
        EngagementParticipation participation,
        Raid raid,
        Integer earnedPoints,
        String description) {
}
