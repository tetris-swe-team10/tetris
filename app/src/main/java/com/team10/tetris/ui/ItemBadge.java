package com.team10.tetris.ui;

import java.util.Map;
import java.util.Objects;

import javafx.scene.image.Image;

/** Final v2 아이템 배지를 메뉴와 보드에서 함께 사용한다. */
public final class ItemBadge {
    private static final Map<String, Image> IMAGES = Map.of(
            "E", load("E"), "B", load("B"), "K", load("K"), "L", load("L"), "W", load("W"));

    private ItemBadge() {}

    public static Image image(String symbol) {
        return IMAGES.get(symbol);
    }

    private static Image load(String symbol) {
        String path = "/com/team10/tetris/wallsiege/items/badge-" + symbol + ".png";
        return new Image(Objects.requireNonNull(ItemBadge.class.getResourceAsStream(path), path));
    }
}
