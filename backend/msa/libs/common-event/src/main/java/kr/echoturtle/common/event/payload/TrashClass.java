package kr.echoturtle.common.event.payload;

import java.util.Arrays;
import java.util.HashMap;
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
 * <p>IoT 하드웨어 또는 upstream 시스템이 wire name 대신 alias (예: {@code PET_BOTTLE},
 * {@code CIGARETTE_BUTT}) 를 발행하는 경우를 위해 {@link #fromWireName(String)} 을 제공한다.
 * alias 목록은 monolithic {@code TrashDetectedEnvelopeAdapter} 의 {@code TRASH_TYPE_ALIASES} 와 동기화한다.</p>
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

    /**
     * wire name 과 alias 통합 조회 테이블.
     *
     * <p>primary wire name (예: {@code plastic_bottle}) 과 IoT 하드웨어 alias
     * (예: {@code PET_BOTTLE}, {@code CIGARETTE_BUTT}) 를 모두 포함한다.
     * 대소문자 구분 없이 조회하려면 {@link #fromWireName(String)} 을 통해 접근한다.</p>
     */
    private static final Map<String, TrashClass> BY_WIRE_NAME;

    static {
        final Map<String, TrashClass> map = new HashMap<>();
        // primary wire name 등록
        for (final TrashClass tc : values()) {
            map.put(tc.wireName, tc);
        }
        // alias 등록 — monolithic TrashDetectedEnvelopeAdapter.TRASH_TYPE_ALIASES 동기화
        map.put("CIGARETTE_BUTT", CIGARETTE);
        map.put("CIGARETTE", CIGARETTE);
        map.put("BOTTLE_CAP", BOTTLE_CAP);
        map.put("PLASTIC_BAG", PLASTIC_BAG);
        map.put("PAPER", PAPER);
        map.put("PET_BOTTLE", PLASTIC_BOTTLE);
        map.put("PLASTIC_BOTTLE", PLASTIC_BOTTLE);
        map.put("CAN", CAN);
        map.put("PLASTIC_CONTAINER", PLASTIC_CONTAINER);
        map.put("STYROFOAM", STYROFOAM);
        map.put("GLASS_BOTTLE", GLASS_BOTTLE);
        BY_WIRE_NAME = Map.copyOf(map);
    }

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

    /**
     * wire name 또는 alias 문자열로 TrashClass 를 조회한다.
     *
     * <p>primary wire name (예: {@code plastic_bottle}) 과 IoT 하드웨어 alias
     * (예: {@code PET_BOTTLE}, {@code CIGARETTE_BUTT}) 를 모두 지원한다.
     * 미지원 wire name 이면 {@code Optional.empty()} 를 반환하므로 호출자가 안전하게 skip 할 수 있다.</p>
     *
     * @param wireName IoT 발행 trash_type 문자열 (nullable)
     * @return matching TrashClass, 없으면 empty
     * @since 2026-05-17
     */
    public static Optional<TrashClass> fromWireName(final String wireName) {
        if (wireName == null || wireName.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_WIRE_NAME.get(wireName));
    }
}
