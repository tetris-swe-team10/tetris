package com.team10.tetris.shop;

import java.util.Objects;

/**
 * 상점에서 파는 스킨 하나. 게임 능력과는 무관한 외형이다.
 *
 * @param id          저장에 쓰는 이름(영문 소문자·하이픈). 한 번 정하면 바꾸지 않는다
 * @param name        화면에 보이는 이름
 * @param description 한 줄 설명
 * @param price       필요한 점수(기본 스킨은 0)
 * @param tint        1인 게임 배경 위에 덮는 색(#rrggbb). 기본 스킨은 null(덮지 않음)
 * @param tintOpacity 덮는 색의 진하기 0~1
 * @param characterImage 4줄 삭제 연출 이미지 자원. 캐릭터가 없으면 null
 */
public record Skin(String id, String name, String description, int price, String tint, double tintOpacity, String characterImage) {
    public Skin(String id, String name, String description, int price, String tint, double tintOpacity) {
        this(id, name, description, price, tint, tintOpacity, null);
    }
    public Skin {
        if (Objects.requireNonNull(id).isBlank()) throw new IllegalArgumentException("id");
        Objects.requireNonNull(name);
        Objects.requireNonNull(description);
        if (price < 0) throw new IllegalArgumentException("price");
        if (tintOpacity < 0 || tintOpacity > 1) throw new IllegalArgumentException("tintOpacity");
    }

    public boolean hasTint() {
        return tint != null && tintOpacity > 0;
    }
}
