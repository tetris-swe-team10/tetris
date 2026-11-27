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
        super(new Image(Objects.requireNonNull(CharacterCutIn.class.getResource(
                "/com/team10/tetris/images/levi.png")).toExternalForm(), SIZE, SIZE, true, true));
        setId("four-line-character");
        setFitWidth(SIZE);
        setFitHeight(SIZE);
        setPreserveRatio(true);
        setManaged(false);
        setMouseTransparent(true);
        setAccessibleText("4줄 이상 삭제 축하 캐릭터");
        relocate(LEFT, 364);
        setVisible(false);
    }

    void play() {
        elapsed = 0;
        setTranslateX(-SIZE - LEFT);
        setVisible(true);
    }

    void advance(int ms) {
        if (!isVisible()) return;
        elapsed = Math.min(2 * SLIDE_MS + HOLD_MS, elapsed + Math.max(0, ms));
        double hidden;
        if (elapsed < SLIDE_MS) hidden = 1 - ease((double) elapsed / SLIDE_MS);
        else if (elapsed < SLIDE_MS + HOLD_MS) hidden = 0;
        else hidden = ease((double) (elapsed - SLIDE_MS - HOLD_MS) / SLIDE_MS);
        setTranslateX(-(SIZE + LEFT) * hidden);
        if (elapsed == 2 * SLIDE_MS + HOLD_MS) setVisible(false);
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
