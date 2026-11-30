package com.team10.tetris.ui;

import java.util.List;
import java.util.function.Consumer;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.settings.DisplayMode;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/** Shared Final v2 V/W background, board and HUD cards. */
public final class BattleDesign {
    public enum Layout {
        WINDOWED(960, 640), FULL_SCREEN(SoloHud.FULLSCREEN_WIDTH, 640), PORTRAIT(640, 900);
        public final double width, height;

        Layout(double width, double height) {
            this.width = width;
            this.height = height;
        }

        public boolean portrait() { return this == PORTRAIT; }
        public double offset() { return (width - 960) / 2; }
    }

    private final GiantApproach backdrop = new GiantApproach();

    public BattleDesign(DesignStage stage) {
        stage.getStylesheets().add(BattleDesign.class.getResource("/com/team10/tetris/battle-design.css").toExternalForm());
        backdrop.install(stage, null);
        backdrop.update(3);
    }

    public void fit(DesignStage stage, Layout layout) {
        stage.setDesignSize(layout.width, layout.height);
        backdrop.fit(layout.width, layout.height, layout.portrait(), layout.portrait() ? 0 : layout.offset() * 2);
    }

    public static Layout layout(DisplayMode selected, double width, double height) {
        if (selected == DisplayMode.FULL_SCREEN) return Layout.FULL_SCREEN;
        if (selected == DisplayMode.PORTRAIT || selected == null && width > 0 && width < height) return Layout.PORTRAIT;
        return Layout.WINDOWED;
    }

    public static void place(Node node, double x, double y, double width, double height) {
        if (node instanceof Region region) SoloHud.fixedSize(region, width, height);
        else if (node instanceof Canvas canvas) {
            canvas.setWidth(width);
            canvas.setHeight(height);
        }
        node.relocate(x, y);
    }

    public static void center(Region region, Layout layout) {
        region.relocate((layout.width - region.getPrefWidth()) / 2, (layout.height - region.getPrefHeight()) / 2);
    }

    public static void board(Region frame, Canvas canvas, double x, double y, double cell, double border) {
        frame.getStyleClass().setAll("battle-board-frame");
        place(frame, x, y, cell * 10 + border * 2, cell * 20 + border * 2);
        place(canvas, x + border, y + border, cell * 10, cell * 20);
    }

    public static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        label.setMouseTransparent(true);
        return label;
    }

    public static void fitResult(Pane panel, List<Button> actions, Layout layout,
            String rowStyle, String nameStyle, String scoreStyle, String verdictStyle) {
        double width = layout.portrait() ? 560 : 440;
        double extra = width - 440;
        place(panel, (layout.width - width) / 2, (layout.height - 330) / 2 + (layout.portrait() ? 0 : 10), width, 330);
        for (Node node : panel.getChildren()) {
            if (node instanceof Label label) label.setPrefWidth(width);
            if (node instanceof Pane row && row.getStyleClass().contains(rowStyle)) {
                place(row, 24, row.getLayoutY(), width - 48, 46);
                for (Node part : row.getChildren()) {
                    if (part.getStyleClass().contains(nameStyle)) place(part, 14, 8, 126 + extra, 29);
                    if (part.getStyleClass().contains(scoreStyle)) place(part, 148 + extra, 8, 175, 29);
                    if (part.getStyleClass().contains(verdictStyle)) place(part, 327 + extra, 8, 50, 29);
                }
            }
        }
        double actionWidth = (width - 56) / 2;
        for (int i = 0; i < actions.size(); i++) place(actions.get(i), 24 + i * (actionWidth + 8), 265, actionWidth, 44);
    }

    public static boolean navigate(List<Button> actions, KeyCode key, Scene scene) {
        int current = scene == null ? -1 : actions.indexOf(scene.getFocusOwner());
        switch (key) {
            case UP, LEFT -> actions.get(Math.floorMod(current < 0 ? -1 : current - 1, actions.size())).requestFocus();
            case DOWN, RIGHT -> actions.get((current + 1) % actions.size()).requestFocus();
            case ENTER, SPACE -> actions.get(Math.max(0, current)).fire();
            default -> { return false; }
        }
        return true;
    }

    public static void mouseControls(Canvas board, Consumer<GameCommand> input) {
        board.setOnMouseClicked(event -> {
            GameCommand command = switch (event.getButton()) {
                case PRIMARY -> event.getX() < board.getWidth() / 3 ? GameCommand.LEFT
                        : event.getX() > board.getWidth() * 2 / 3 ? GameCommand.RIGHT : GameCommand.ROTATE;
                case SECONDARY -> GameCommand.HARD_DROP;
                case MIDDLE -> GameCommand.HOLD;
                default -> null;
            };
            if (command != null) input.accept(command);
        });
        board.setOnScroll(event -> {
            if (event.getDeltaY() < 0) input.accept(GameCommand.DOWN);
        });
    }

    public static final class Preview extends Pane {
        private final PreviewCard next = new PreviewCard("NEXT", "battle-next-card");
        private final PreviewCard hold = new PreviewCard("HOLD", "battle-hold-card");

        public Preview() {
            getChildren().addAll(next, hold);
            setMouseTransparent(true);
        }

        public void fit(double x, double y, double width, double cardHeight, double gap) {
            place(this, x, y, width, 2 * cardHeight + gap);
            place(next, 0, 0, width, cardHeight);
            place(hold, 0, cardHeight + gap, width, cardHeight);
            next.fit(width, cardHeight);
            hold.fit(width, cardHeight);
        }

        public void draw(BoardRenderer renderer, GameSnapshot snapshot) {
            renderer.drawNext(next.canvas, snapshot);
            renderer.drawHold(hold.canvas, snapshot);
        }
    }

    private static final class PreviewCard extends Pane {
        private final Canvas canvas = new Canvas();
        private final Label title;
        private final Region accent = new Region();

        PreviewCard(String name, String cssClass) {
            getStyleClass().addAll("battle-card", cssClass);
            title = label(name, "battle-caption");
            accent.getStyleClass().add("battle-preview-accent");
            getChildren().addAll(title, accent, canvas);
        }

        void fit(double width, double height) {
            place(title, 14, 8, width - 28, 15);
            place(accent, 14, 24, 16, 2);
            double canvasWidth = Math.min(116, width - 16);
            place(canvas, (width - canvasWidth) / 2, 29, canvasWidth, height - 35);
        }
    }

    public static final class Queue extends Pane {
        private final Label title = label("받을 공격", "battle-caption");
        private final Label count = label("", "battle-caption");
        private final Canvas cells = new Canvas();

        public Queue() {
            getStyleClass().addAll("battle-card", "battle-attack-card");
            count.setAlignment(Pos.CENTER_RIGHT);
            getChildren().addAll(title, count, cells);
            setMouseTransparent(true);
        }

        public void fit(double width, double height) {
            double side = Math.min(width - 30, height - 44);
            place(title, 10, 8, width - 74, 16);
            place(count, width - 65, 8, 55, 16);
            place(cells, (width - side) / 2, (height - side + 26) / 2, side, side);
        }

        public void draw(BoardRenderer renderer, AttackLines pending) {
            count.setText(pending.size() + " / " + AttackLines.MAX_PENDING_LINES + "줄");
            renderer.drawPendingAttack(cells, pending);
        }
    }

    public static final class ItemCard extends Pane {
        private final ImageView icon = new ImageView();
        private final Label description = label("", "battle-item");

        public ItemCard() {
            getStyleClass().addAll("battle-card", "battle-item-card");
            setMouseTransparent(true);
            icon.setFitWidth(26);
            icon.setFitHeight(26);
            icon.setPreserveRatio(true);
            icon.relocate(10, 10);
            getChildren().addAll(icon, description);
            description.setWrapText(true);
        }

        public void fit(double width, double height) {
            place(description, 44, 3, width - 52, height - 6);
        }

        public void update(GameSnapshot snapshot) {
            var current = snapshot.currentBlock();
            var item = current != null && current.item() != null ? current.item() : snapshot.nextBlock().item();
            String penalty = snapshot.blackoutActive() ? "B" : snapshot.rotationLocked() ? "K" : null;
            setVisible(penalty != null || item != null);
            if (penalty != null) {
                icon.setImage(ItemPictogram.image(penalty));
                description.setText(snapshot.blackoutActive() ? "암전 · 제한된 시야" : "회전 잠금 · 현재 블록");
            } else if (item != null) {
                icon.setImage(ItemPictogram.image(item.symbol()));
                description.setText(item.description());
            }
        }
    }
}
