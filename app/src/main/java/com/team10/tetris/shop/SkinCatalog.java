package com.team10.tetris.shop;

import java.util.List;
import java.util.Optional;

import com.team10.tetris.profile.GuestProfile;

/**
 * 기존 배경 스킨과 사용자 제공 이미지의 구매형 캐릭터 목록. 캐릭터 가격은 우선 5,000점이다.
 * 목록에 없는 id는 기본 스킨으로 본다.
 */
public final class SkinCatalog {
    public static final Skin DEFAULT = new Skin(GuestProfile.DEFAULT_SKIN, "기본", "기본 배경 · 캐릭터 미장착", 0, null, 0);
    public static final int CHARACTER_PRICE = 5000; // 사용자 가격 미지정: 첫 구현 기본값

    private static final List<Skin> ALL = List.of(
            DEFAULT,
            new Skin("crimson-dusk", "붉은 노을", "성벽이 붉게 물드는 저녁 하늘.", 1000, "#c2402a", 0.24),
            new Skin("midnight", "한밤 성벽", "푸른 밤공기가 감도는 어두운 성벽.", 1000, "#2a4fa0", 0.32),
            new Skin("forest", "숲의 성벽", "이끼 낀 초록빛 성벽.", 2500, "#2f8a4a", 0.26),
            new Skin("golden-hour", "황금 노을", "금빛으로 번지는 해질녘.", 4000, "#d4a020", 0.26),
            // 기존 애니 구매·장착 기록과 이미지 경로를 유지하고 엘빈으로 교체한다.
            character("levi", "리바이"), character("annie", "엘빈"), character("mikasa", "미카사"),
            character("hange", "한지"), character("eren", "에렌"));

    private static Skin character(String id, String name) {
        return new Skin(id, name, "4줄 삭제 시 등장", CHARACTER_PRICE, null, 0,
                "/com/team10/tetris/images/" + id + ".png");
    }

    private SkinCatalog() { }

    public static List<Skin> all() {
        return ALL;
    }

    public static Optional<Skin> find(String id) {
        return ALL.stream().filter(skin -> skin.id().equals(id)).findFirst();
    }

    /** 장착한 스킨. 목록에 없으면 기본 스킨. */
    public static Skin of(GuestProfile profile) {
        return find(profile.equippedSkin()).orElse(DEFAULT);
    }
}
