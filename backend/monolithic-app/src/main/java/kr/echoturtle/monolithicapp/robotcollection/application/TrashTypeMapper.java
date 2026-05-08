package kr.echoturtle.monolithicapp.robotcollection.application;

import java.util.Objects;
import java.util.Optional;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.robotcollection.domain.TrashType;

/**
 * robotcollection 도메인 {@link TrashType} (6종) 을 read contract {@link TrashReportType} (9종) 으로 변환한다.
 *
 * <p>9종 중 매핑 가능한 4종만 변환되며, {@code ORGANIC}/{@code OTHER} 처럼 9종 어디에도 깔끔히 맞지 않는 항목은
 * 비어 있는 {@link Optional} 을 반환한다. 호출 측은 응답에 포함할지 결정한다.
 *
 * <p>매핑 룰:
 * <ul>
 *   <li>{@code PLASTIC} → {@code PLASTIC_BOTTLE} (대표 plastic)</li>
 *   <li>{@code METAL} → {@code CAN}</li>
 *   <li>{@code PAPER} → {@code PAPER}</li>
 *   <li>{@code GLASS} → {@code GLASS_BOTTLE}</li>
 *   <li>{@code ORGANIC}, {@code OTHER} → empty</li>
 * </ul>
 *
 * @since 2026-05-08
 */
public final class TrashTypeMapper {

    private TrashTypeMapper() {
        throw new AssertionError("utility class — instantiation forbidden");
    }

    /**
     * {@link TrashType} 을 {@link TrashReportType} 으로 변환한다. 매핑되지 않으면 empty 를 반환한다.
     *
     * @param trashType robot collection 분류. {@code null} 이 아니어야 한다
     * @return 매핑된 {@link TrashReportType} Optional
     * @since 2026-05-08
     */
    public static Optional<TrashReportType> fromTrashType(final TrashType trashType) {
        Objects.requireNonNull(trashType, "trashType must not be null");
        return switch (trashType) {
            case PLASTIC -> Optional.of(TrashReportType.PLASTIC_BOTTLE);
            case METAL -> Optional.of(TrashReportType.CAN);
            case PAPER -> Optional.of(TrashReportType.PAPER);
            case GLASS -> Optional.of(TrashReportType.GLASS_BOTTLE);
            case ORGANIC, OTHER -> Optional.empty();
        };
    }
}
