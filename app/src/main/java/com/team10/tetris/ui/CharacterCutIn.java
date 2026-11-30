package com.team10.tetris.ui;

import java.util.Objects;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

/** 게임 루프 시간으로만 움직여 일시정지·화면 이탈 시 함께 멈춘다. */
final class CharacterCutIn extends ImageView {
    static final int SLIDE_MS = 350, HOLD_MS = 2000;
    private static final String DEFAULT_IMAGE = "/com/team10/tetris/images/levi.png";
    private static final double SIZE = 320, LEFT = 16, TOP = 320;
    private static final double PORTRAIT_SIZE = 194, PORTRAIT_X = 426, PORTRAIT_Y = 650, PORTRAIT_WIDTH = 640;
    private int elapsed;
    /** 세로 화면에서는 오른쪽에서 나오고 그림을 좌우로 뒤집어 안쪽(왼쪽)을 보게 한다. */
    private boolean portrait;

    CharacterCutIn() {
        this(DEFAULT_IMAGE);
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
        relocate(LEFT, TOP);
        setVisible(false);
    }

    void useImage(String resource) {
        setVisible(false);
        String path = resource == null ? DEFAULT_IMAGE : resource;
        setImage(new Image(Objects.requireNonNull(CharacterCutIn.class.getResource(path)).toExternalForm(),
                SIZE, SIZE, true, true));
    }

    void play() {
        elapsed = 0;
        setTranslateX(offscreen());
        setVisible(true);
    }

    void advance(int ms) {
        if (!isVisible()) return;
        elapsed = Math.min(2 * SLIDE_MS + HOLD_MS, elapsed + Math.max(0, ms));
        double hidden;
        if (elapsed < SLIDE_MS) hidden = 1 - ease((double) elapsed / SLIDE_MS);
        else if (elapsed < SLIDE_MS + HOLD_MS) hidden = 0;
        else hidden = ease((double) (elapsed - SLIDE_MS - HOLD_MS) / SLIDE_MS);
        setTranslateX(offscreen() * hidden);
        if (elapsed == 2 * SLIDE_MS + HOLD_MS) setVisible(false);
    }

    void layoutFor(boolean portrait) {
        this.portrait = portrait;
        setFitWidth(portrait ? PORTRAIT_SIZE : SIZE);
        setFitHeight(portrait ? PORTRAIT_SIZE : SIZE);
        setScaleX(portrait ? -1 : 1);
        relocate(portrait ? PORTRAIT_X : LEFT, portrait ? PORTRAIT_Y : TOP);
        if (isVisible()) advance(0);
    }

    /** 화면 밖에 숨었을 때의 가로 이동량: 가로 화면은 왼쪽으로, 세로 화면은 오른쪽으로 나간다. */
    private double offscreen() {
        return portrait ? PORTRAIT_WIDTH - getLayoutX() : -(getFitWidth() + getLayoutX());
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
