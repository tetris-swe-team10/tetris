package com.team10.tetris.shop;

import java.util.HashMap;
import java.util.Map;

import javafx.scene.image.Image;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundPosition;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import javafx.scene.layout.Region;

/** 상점과 게임에서 같은 원화를 비율을 유지하며 배경 영역에 채운다. FX 스레드에서 사용한다. */
public final class SkinArtwork {
    private static final Map<String, Background> BACKGROUNDS = new HashMap<>();

    private SkinArtwork() { }

    public static boolean apply(Region region, Skin skin) {
        Background background = skin.hasCustomBackground()
                ? BACKGROUNDS.computeIfAbsent(skin.backgroundResource(), SkinArtwork::load)
                : null;
        region.setBackground(background);
        return background != null;
    }

    private static Background load(String resource) {
        var url = SkinArtwork.class.getResource(resource);
        if (url == null) return null;
        Image image = new Image(url.toExternalForm());
        if (image.isError()) return null;
        BackgroundSize cover = new BackgroundSize(0, 0, false, false, false, true);
        return new Background(new BackgroundImage(image, BackgroundRepeat.NO_REPEAT, BackgroundRepeat.NO_REPEAT,
                BackgroundPosition.CENTER, cover));
    }
}
