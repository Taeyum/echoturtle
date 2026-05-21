package kr.echoturtle.monolithicapp.common.trash;

/**
 * raid record 응답에 노출하는 쓰레기 종류를 정의한다.
 *
 * <p>IoT vision class ({@code iot.domain.vo.TrashClass}) 와 동일한 9종을 그대로 노출하여
 * mapping 변환 없이 raw count 를 frontend 에 전달한다. engagement DTO 가 robotcollection·iot
 * 도메인 enum 을 직접 import 하지 않도록 본 enum 을 read contract 의 단일 출처로 사용한다.
 *
 * @since 2026-05-08
 */
public enum TrashReportType {

    /** 담배꽁초를 나타낸다. */
    CIGARETTE("담배꽁초"),

    /** 병뚜껑을 나타낸다. */
    BOTTLE_CAP("병뚜껑"),

    /** 비닐 봉투를 나타낸다. */
    PLASTIC_BAG("비닐봉투"),

    /** 종이류를 나타낸다. */
    PAPER("종이"),

    /** 페트병 (플라스틱 보틀) 을 나타낸다. */
    PLASTIC_BOTTLE("페트병"),

    /** 캔류를 나타낸다. */
    CAN("캔"),

    /** 플라스틱 용기를 나타낸다. */
    PLASTIC_CONTAINER("플라스틱 용기"),

    /** 스티로폼을 나타낸다. */
    STYROFOAM("스티로폼"),

    /** 유리병을 나타낸다. */
    GLASS_BOTTLE("유리병");

    private final String label;

    TrashReportType(final String label) {
        this.label = label;
    }

    /**
     * 한국어 표시 라벨을 반환한다.
     *
     * @return 응답에 노출되는 한국어 라벨
     * @since 2026-05-08
     */
    public String label() {
        return this.label;
    }
}
