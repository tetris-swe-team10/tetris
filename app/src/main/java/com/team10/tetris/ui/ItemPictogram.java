package com.team10.tetris.ui;

import java.util.Map;
import java.util.Objects;

import javafx.scene.image.Image;

/** Final v2 아이템 그림 아이콘을 메뉴와 보드에서 함께 사용한다. */
public final class ItemPictogram {
    private static final Map<String, Image> IMAGES = Map.of(
            "E", load("E"), "B", load("B"), "K", load("K"), "L", load("L"), "W", load("W"));

    private ItemPictogram() {}

    public static Image image(String symbol) {
        return symbol == null ? null : IMAGES.get(symbol);
    }

    private static Image load(String symbol) {
        String path = "/com/team10/tetris/wallsiege/items/pictogram-" + symbol + ".png";
        return new Image(Objects.requireNonNull(ItemPictogram.class.getResource(path), path).toExternalForm());
    }
}
