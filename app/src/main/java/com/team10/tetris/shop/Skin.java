package com.team10.tetris.shop;

import java.util.Objects;

/**
 * 상점에서 파는 스킨 하나. 게임 능력과는 무관한 외형이다.
 *
 * @param id          저장에 쓰는 이름(영문 소문자·하이픈). 한 번 정하면 바꾸지 않는다
 * @param name        화면에 보이는 이름
 * @param description 한 줄 설명
 * @param price       필요한 점수(기본 스킨은 0)
 * @param backgroundResource 1인 게임 배경 원화 경로. 기본·캐릭터 상품은 null
 * @param characterImage 4줄 삭제 연출 이미지 자원. 캐릭터가 없으면 null
 */
public record Skin(String id, String name, String description, int price, String backgroundResource, String characterImage) {
    public Skin {
        if (Objects.requireNonNull(id).isBlank()) throw new IllegalArgumentException("id");
        Objects.requireNonNull(name);
        Objects.requireNonNull(description);
        if (price < 0) throw new IllegalArgumentException("price");
    }

    public boolean hasCustomBackground() {
        return backgroundResource != null;
    }
}
