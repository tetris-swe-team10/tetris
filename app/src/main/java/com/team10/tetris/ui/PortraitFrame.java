package com.team10.tetris.ui;

import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * 세로 모드에서 창이 가로로 넓어져도(최대화 등) 화면이 가로 배치로 바뀌지 않게 하는 틀.
 * 안의 화면을 항상 세로 모양(너비:높이 ≤ 640:900)으로 맞춰 가운데에 놓고, 남는 좌우는 어두운 바탕으로 비워 둔다.
 * 창이 이미 세로 모양이면 안의 화면이 창을 꽉 채운다.
 */
public final class PortraitFrame extends Pane {
    /** 세로 시안의 너비/높이 비율. */
    public static final double RATIO = 640.0 / 900;

    private final Region content;

    public PortraitFrame(Region content) {
        this.content = content;
        setStyle("-fx-background-color: #120c0a;");
        getChildren().add(content);
    }

    public Region content() {
        return content;
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth(), height = getHeight();
        double contentWidth = width > height * RATIO ? height * RATIO : width;
        content.resizeRelocate((width - contentWidth) / 2, 0, contentWidth, height);
    }
}
