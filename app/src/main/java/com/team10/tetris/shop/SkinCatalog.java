package com.team10.tetris.shop;

import java.util.List;
import java.util.Optional;

import com.team10.tetris.profile.GuestProfile;

/**
 * 상점 목록. 지금은 배경색만 바꾸는 스킨 4종과 기본 스킨인 <b>테스트용 임시 스킨</b>이다(이름·색·값은 첫 버전 제안이며 팀 합의 전,
 * 실제 스킨 디자인은 docs/coordination/requests/R-A-004.md의 시안 요청 11번).
 * 캐릭터별 등장 이미지(리바이·아르민 등)는 그림이 준비되면 {@link Skin}에 항목을 더해 등록한다.
 * 목록에 없는 id는 기본 스킨으로 본다.
 */
public final class SkinCatalog {
    public static final Skin DEFAULT = new Skin(GuestProfile.DEFAULT_SKIN, "기본", "원래의 석양 성벽. 리바이 연출을 쓴다.", 0, null, 0);

    private static final List<Skin> ALL = List.of(
            DEFAULT,
            new Skin("crimson-dusk", "붉은 노을", "성벽이 붉게 물드는 저녁 하늘.", 1000, "#c2402a", 0.24),
            new Skin("midnight", "한밤 성벽", "푸른 밤공기가 감도는 어두운 성벽.", 1000, "#2a4fa0", 0.32),
            new Skin("forest", "숲의 성벽", "이끼 낀 초록빛 성벽.", 2500, "#2f8a4a", 0.26),
            new Skin("golden-hour", "황금 노을", "금빛으로 번지는 해질녘.", 4000, "#d4a020", 0.26));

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
