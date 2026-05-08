package kr.echoturtle.monolithicapp.iot.domain.vo;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * IoT vision model 이 발행하는 쓰레기 class id 와 canonical wire name 을 정의한다.
 *
 * <p>MQTT sensor payload 의 {@code class_id} 를 backend 내부 canonical {@code class_name} 으로
 * 변환하는 단일 source of truth 이다.</p>
 *
 * @since 2026-05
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

    /** @return IoT model class id. */
    public int classId() {
        return this.classId;
    }

    /** @return MQTT contract 에 사용하는 canonical class name. */
    public String wireName() {
        return this.wireName;
    }

    /**
     * class id 로 TrashClass 를 조회한다.
     *
     * @param classId IoT model class id
     * @return matching TrashClass
     * @throws IllegalArgumentException 지원하지 않는 class id 인 경우
     * @since 2026-05
     */
    public static TrashClass fromClassId(final int classId) {
        final TrashClass trashClass = BY_CLASS_ID.get(classId);
        if (trashClass == null) {
            throw new IllegalArgumentException("unsupported trash class id: " + classId);
        }
        return trashClass;
    }
}
