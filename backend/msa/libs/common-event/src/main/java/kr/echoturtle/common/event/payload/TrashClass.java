package kr.echoturtle.common.event.payload;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * IoT vision model 이 발행하는 쓰레기 class id 와 canonical wire name 을 정의한다.
 *
 * <p>MQTT sensor payload 의 {@code class_id} 를 backend 내부 canonical {@code class_name} 으로
 * 변환하는 단일 source of truth 이다. class_id 0~8 이 정의되며, 범위 밖 id 는
 * {@link #fromClassId(Integer)} 에서 {@code Optional.empty()} 를 반환한다.</p>
 *
 * @since 2026-05-17
 */
public enum TrashClass {

    CIGARETTE(0, "cigarette"),
    BOTTLE_CAP(1, "bottle_cap"),
    PLASTIC_BAG(2, "plastic_bag"),
    PAPER(3, "paper"),
    PLASTIC_BOTTLE(4, "plastic_bottle"),
    CAN(5, "can"),
    PLASTIC_CONTAINER(6, "plastic_container"),
    STYROFOAM(7, "styrofoam"),
    GLASS_BOTTLE(8, "glass_bottle");

    private static final Map<Integer, TrashClass> BY_CLASS_ID =
            Arrays.stream(values())
                    .collect(Collectors.toUnmodifiableMap(TrashClass::classId, Function.identity()));

    private final int classId;
    private final String wireName;

    TrashClass(final int classId, final String wireName) {
        this.classId = classId;
        this.wireName = wireName;
    }

    /**
     * IoT model class id 를 반환한다.
     *
     * @return 클래스 코드 (0~8)
     */
    public int classId() {
        return this.classId;
    }

    /**
     * MQTT contract 에 사용하는 canonical class name 을 반환한다.
     *
     * @return snake_case 형식의 wire name
     */
    public String wireName() {
        return this.wireName;
    }

    /**
     * class id 로 TrashClass 를 조회한다.
     *
     * <p>지원하지 않는 id 이면 {@code Optional.empty()} 를 반환한다.
     * 호출자는 예외 없이 비정상 id 를 안전하게 처리할 수 있다.</p>
     *
     * @param classId IoT model class id (nullable)
     * @return matching TrashClass, 없으면 empty
     * @since 2026-05-17
     */
    public static Optional<TrashClass> fromClassId(final Integer classId) {
        if (classId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_CLASS_ID.get(classId));
    }
}
