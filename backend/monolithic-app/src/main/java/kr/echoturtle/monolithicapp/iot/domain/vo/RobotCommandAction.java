package kr.echoturtle.monolithicapp.iot.domain.vo;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 백엔드 → 잿슨 명령 (`command` envelope.data.action) 의 11종 가능값.
 *
 * <p>하드웨어팀 명세 (`hw_api/messages/message_schema.md` 5절) 와 1:1.
 * 각 action 은 envelope.data 안에 필요한 추가 필드(`requiredFields`) 를 명시한다 —
 * `IssueRobotCommandService` 가 publish 전에 이 정합성을 검증한다.</p>
 *
 * <p>본 enum 은 inbound `TrashClass` (vo) 와 동일한 wire-format SoT 패턴이다.</p>
 *
 * @since 2026-05
 */
public enum RobotCommandAction {

    /** 자율 배회 시작. */
    START_PATROL(Set.of()),
    /** 현재 동작 정지 후 대기. */
    STOP(Set.of()),
    /** 현재 작업 중단 후 시작 위치로 복귀하고 종료. */
    END_PLOGGING(Set.of()),
    /** 즉시 비상정지. */
    EMERGENCY_STOP(Set.of()),
    /** 비상정지/일시정지 해제. */
    RESUME(Set.of()),
    /** 특정 쓰레기 처리. */
    CLEAN_TRASH(Set.of("trash_id", "cleaning_method", "position")),
    /** 지정 지점으로 복귀 (데이터 없음 또는 좌표 — 명세 미상세). */
    RETURN_TO_POINT(Set.of()),
    /** 수동조종 모드 진입. */
    SET_MODE_MANUAL(Set.of()),
    /** 자율 모드 복귀. */
    SET_MODE_AUTO(Set.of()),
    /** 음성/문장 출력. */
    SPEAK(Set.of("text")),
    /** LED/고개/동작 표현. */
    EXPRESS(Set.of("expression"));

    private static final Map<String, RobotCommandAction> BY_NAME =
            Arrays.stream(values())
                    .collect(Collectors.toUnmodifiableMap(Enum::name, Function.identity()));

    private final Set<String> requiredFields;

    RobotCommandAction(final Set<String> requiredFields) {
        this.requiredFields = requiredFields;
    }

    /**
     * envelope.data 안에 반드시 존재해야 하는 키 집합.
     *
     * @return 빈 집합(필수 없음) 또는 키 목록
     * @since 2026-05
     */
    public Set<String> requiredFields() {
        return this.requiredFields;
    }

    /**
     * 명세 이름(대문자 snake_case) 으로 enum 을 찾는다.
     *
     * @param name 이름
     * @return action 또는 empty
     * @since 2026-05
     */
    public static Optional<RobotCommandAction> from(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_NAME.get(name));
    }
}
