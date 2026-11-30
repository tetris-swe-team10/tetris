package com.team10.tetris.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * Figma 시안(960x640) 좌표 그대로 배치한 화면을 창 크기에 맞춰 통째로 확대·축소한다. 스크롤을 쓰지 않는다.
 * 층은 추가한 순서대로 쌓인다. {@link #layer}는 시안 크기로 함께 확대·축소되고,
 * {@link #fullBleed}는 창 전체를 덮는 배경(성벽·어둡게 가림 등)이다.
 */
public final class DesignStage extends Pane {
    public static final double WIDTH = 960, HEIGHT = 640;
    private final List<Pane> layers = new ArrayList<>();
    private final List<Region> fullBleeds = new ArrayList<>();
    private double designWidth, designHeight;

    public DesignStage() {
        this(WIDTH, HEIGHT);
    }

    /** V13 시안(1180×750)처럼 960×640과 다른 크기로 그린 화면용. */
    public DesignStage(double designWidth, double designHeight) {
        this.designWidth = designWidth;
        this.designHeight = designHeight;
        setMinSize(0, 0);
    }

    /** 시안 좌표(왼쪽 위 기준)로 배치할 층을 만들어 맨 위에 쌓는다. */
    public Pane layer(Node... children) {
        Pane layer = new Pane(children);
        // 층의 빈 곳은 클릭을 아래 층으로 통과시킨다. 아니면 위에 쌓인 빈 층(설정 창 자리 등)이 아래 버튼을 가린다.
        layer.setPickOnBounds(false);
        layer.setPrefSize(designWidth, designHeight);
        layer.setMinSize(designWidth, designHeight);
        layer.setMaxSize(designWidth, designHeight);
        layers.add(layer);
        getChildren().add(layer);
        return layer;
    }

    /** 화면 밖에서 진입하는 연출이 시안 바깥 여백에 보이지 않도록 자른다. */
    public Pane clippedLayer(Node... children) {
        Pane layer = layer(children);
        var clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(layer.widthProperty());
        clip.heightProperty().bind(layer.heightProperty());
        layer.setClip(clip);
        return layer;
    }

    /** 시안 크기를 바꾼다(가로↔세로 배치). 이미 만든 층도 새 크기로 맞춘다. */
    public void setDesignSize(double width, double height) {
        designWidth = width;
        designHeight = height;
        for (Pane layer : layers) {
            layer.setPrefSize(width, height);
            layer.setMinSize(width, height);
            layer.setMaxSize(width, height);
        }
        requestLayout();
    }

    /** {@link #layer}로 만든 층을 없앤다(가운데 창을 닫을 때). */
    public void removeLayer(Pane layer) {
        layers.remove(layer);
        getChildren().remove(layer);
    }

    /** 창 전체를 덮는 층. 마우스 입력은 아래로 통과시킨다. */
    public void fullBleed(Region region) {
        region.setMouseTransparent(true);
        fullBleeds.add(region);
        getChildren().add(region);
    }

    @Override protected void layoutChildren() {
        double scale = Math.max(.1, Math.min(getWidth() / designWidth, getHeight() / designHeight));
        for (Region region : fullBleeds) region.resizeRelocate(0, 0, getWidth(), getHeight());
        for (Pane layer : layers) {
            layer.resize(designWidth, designHeight);
            layer.setScaleX(scale);
            layer.setScaleY(scale);
            // 크기 조절은 중심 기준이라 왼쪽 위 모서리가 맞도록 옮기고, 창과 시안의 가로세로 비율이 달라 남는 쪽은 양쪽에 똑같이 나눠 가운데에 놓는다.
            double spareX = Math.max(0, getWidth() - designWidth * scale);
            double spareY = Math.max(0, getHeight() - designHeight * scale);
            layer.setLayoutX(spareX / 2 - designWidth * (1 - scale) / 2);
            layer.setLayoutY(spareY / 2 - designHeight * (1 - scale) / 2);
        }
    }
}
