package com.team10.tetris.shop;

import java.util.List;
import java.util.Optional;

import com.team10.tetris.profile.GuestProfile;

/** 1인 게임 배경과 4줄 삭제 캐릭터 상품. 저장된 스킨 ID를 유지한다. */
public final class SkinCatalog {
    public static final Skin DEFAULT = new Skin(GuestProfile.DEFAULT_SKIN, "기본", "기존 석양 성벽", 0, null, null);
    public static final int CHARACTER_PRICE = 5000;

    private static final List<Skin> ALL = List.of(
            DEFAULT,
            theme("crimson-dusk", "붉은 노을", "붉은 사암 아치가 있는 협곡", 1000),
            theme("midnight", "한밤 성벽", "달빛이 비치는 항구 요새", 1000),
            theme("forest", "숲의 성벽", "안개 낀 숲과 이끼 덮인 유적", 2500),
            theme("golden-hour", "황금 노을", "황금빛 구름 위에 자리한 산성", 4000),
            // 기존 구매 ID·이미지 경로를 유지하고 표시 이름과 이미지를 엘빈으로 교체한다.
            character("levi", "리바이"), character("annie", "엘빈"), character("mikasa", "미카사"),
            character("hange", "한지"), character("eren", "에렌"));

    private static Skin theme(String id, String name, String description, int price) {
        return new Skin(id, name, description, price, "/com/team10/tetris/wallsiege/themes/" + id + ".png", null);
    }

    private static Skin character(String id, String name) {
        return new Skin(id, name, "4줄 삭제 시 등장", CHARACTER_PRICE, null, "/com/team10/tetris/images/" + id + ".png");
    }

    private SkinCatalog() { }

    public static List<Skin> all() {
        return ALL;
    }

    public static Optional<Skin> find(String id) {
        return ALL.stream().filter(skin -> skin.id().equals(id)).findFirst();
    }

    public static Skin backgroundOf(GuestProfile profile) {
        return find(profile.equippedBackground()).filter(skin -> skin.characterImage() == null).orElse(DEFAULT);
    }

    public static Skin characterOf(GuestProfile profile) {
        return find(profile.equippedCharacter()).filter(skin -> skin.characterImage() != null).orElse(DEFAULT);
    }

    public static boolean isEquipped(GuestProfile profile, Skin skin) {
        return skin.equals(skin.characterImage() == null ? backgroundOf(profile) : characterOf(profile));
    }
}
