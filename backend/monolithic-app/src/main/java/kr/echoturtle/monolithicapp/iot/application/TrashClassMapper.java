package kr.echoturtle.monolithicapp.iot.application;

import java.util.Objects;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.iot.domain.vo.TrashClass;

/**
 * IoT {@link TrashClass} 를 read contract enum 인 {@link TrashReportType} 으로 변환한다.
 *
 * <p>두 enum 의 항목 이름이 1:1 동일하므로 enum name 으로 직접 변환한다.
 *
 * @since 2026-05-08
 */
public final class TrashClassMapper {

    private TrashClassMapper() {
        throw new AssertionError("utility class — instantiation forbidden");
    }

    /**
     * IoT {@link TrashClass} 를 그에 대응하는 {@link TrashReportType} 으로 변환한다.
     *
     * @param trashClass IoT vision class. {@code null} 이 아니어야 한다
     * @return 동일한 이름의 {@link TrashReportType}
     * @since 2026-05-08
     */
    public static TrashReportType fromTrashClass(final TrashClass trashClass) {
        Objects.requireNonNull(trashClass, "trashClass must not be null");
        return TrashReportType.valueOf(trashClass.name());
    }
}
