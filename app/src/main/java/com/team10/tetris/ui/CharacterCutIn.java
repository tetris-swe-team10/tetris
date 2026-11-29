package com.team10.tetris.ui;

import java.util.Objects;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

/** 게임 루프 시간으로만 움직여 일시정지·화면 이탈 시 함께 멈춘다. */
final class CharacterCutIn extends ImageView {
    static final int SLIDE_MS = 350, HOLD_MS = 2000;
    private static final double SIZE = 260, LEFT = 16;
    private int elapsed;

    CharacterCutIn() {
        this("/com/team10/tetris/images/levi.png");
    }
    CharacterCutIn(String resource) {
        useImage(resource);
        setId("four-line-character");
        setFitWidth(SIZE);
        setFitHeight(SIZE);
        setPreserveRatio(true);
        setManaged(false);
        setMouseTransparent(true);
        setAccessibleText("4줄 이상 삭제 축하 캐릭터");
        relocate(LEFT, 460);
        setVisible(false);
    }

    void useImage(String resource) {
        setVisible(false);
        setImage(resource == null ? null : new Image(Objects.requireNonNull(CharacterCutIn.class.getResource(resource)).toExternalForm(), SIZE, SIZE, true, true));
    }

    void play() {
        if (getImage() == null) return;
        elapsed = 0;
        setTranslateX(-getFitWidth() - getLayoutX());
        setVisible(true);
    }

    void advance(int ms) {
        if (!isVisible()) return;
        elapsed = Math.min(2 * SLIDE_MS + HOLD_MS, elapsed + Math.max(0, ms));
        double hidden;
        if (elapsed < SLIDE_MS) hidden = 1 - ease((double) elapsed / SLIDE_MS);
        else if (elapsed < SLIDE_MS + HOLD_MS) hidden = 0;
        else hidden = ease((double) (elapsed - SLIDE_MS - HOLD_MS) / SLIDE_MS);
        setTranslateX(-(getFitWidth() + getLayoutX()) * hidden);
        if (elapsed == 2 * SLIDE_MS + HOLD_MS) setVisible(false);
    }

    void layoutFor(boolean portrait) {
        setFitWidth(portrait ? 128 : SIZE);
        setFitHeight(portrait ? 128 : SIZE);
        relocate(portrait ? 388 : LEFT, portrait ? 766 : 460);
        if (isVisible()) advance(0);
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
