package com.team10.tetris.shop;

import java.util.List;
import java.util.Optional;

import com.team10.tetris.profile.GuestProfile;

/** 상점 테마 목록. 프로필에 저장된 기존 스킨 ID를 유지한다. */
public final class SkinCatalog {
    public static final Skin DEFAULT = new Skin(GuestProfile.DEFAULT_SKIN, "기본", "원래의 석양 성벽입니다.", 0, null);

    private static final List<Skin> ALL = List.of(
            DEFAULT,
            theme("crimson-dusk", "붉은 노을", "붉은 사암 아치가 있는 협곡.", 1000),
            theme("midnight", "한밤 성벽", "달빛이 비치는 항구 요새.", 1000),
            theme("forest", "숲의 성벽", "안개 낀 숲과 이끼 덮인 유적.", 2500),
            theme("golden-hour", "황금 노을", "황금빛 구름 위에 자리한 산성.", 4000));

    private static Skin theme(String id, String name, String description, int price) {
        String resource = "/com/team10/tetris/wallsiege/themes/" + id + ".png";
        return new Skin(id, name, description, price, resource);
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
