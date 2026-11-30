package com.team10.tetris.ui;

import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameSnapshot;

import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

import static com.team10.tetris.ui.GameView.text;
import static com.team10.tetris.ui.SoloHud.fixedSize;

/** Item-only progress, next-piece ability and active penalties from the T design. */
final class SoloItemHud {
    private final Label countdown = text("", "solo-speed-title", 0, 0);
    private final ProgressBar meter = new ProgressBar();
    private final Label demo = text("", "v13-dim", 0, 0);
    private final VBox progress = new VBox(5, countdown, meter, demo);
    private final ImageView icon = new ImageView();
    private final Label name = text("", "v13-head", 0, 0);
    private final Label description = text("", "v13-dim", 0, 0);
    private final VBox details = new VBox(5, text("다음 블록", "v13-sub", 0, 0), name, description);
    private final Pane card = new Pane(icon, details);
    private final Label penalty = text("", "v13-penalty", 0, 0);

    SoloItemHud() {
        demo.setTooltip(new javafx.scene.control.Tooltip("1 작은 폭탄 · 2 암전 · 3 회전 잠금 · 4 무게추 · 5 줄 삭제 · 6 한 줄 · 7 네 줄 시연"));
        progress.setId("solo-item-progress");
        meter.getStyleClass().add("solo-item-meter");
        card.getStyleClass().add("solo-preview-card");
        description.setId("next-item-description");
        name.setId("next-item-name");
        description.setWrapText(true);
        details.relocate(62, 10);
        icon.setFitWidth(36);
        icon.setFitHeight(36);
        icon.setPreserveRatio(true);
        icon.relocate(14, 17);
        penalty.setMouseTransparent(true);
    }

    VBox progress() { return progress; }
    Pane card() { return card; }
    Label penalty() { return penalty; }

    void fit(boolean portrait) {
        double width = portrait ? 194 : 260;
        fixedSize(card, width, portrait ? 120 : 98);
        meter.setPrefWidth(portrait ? 194 : 240);
        details.setPrefWidth(width - 72);
        details.setMaxWidth(width - 72);
        description.setMaxWidth(width - 72);
    }

    void update(GameEngine engine, GameSnapshot snapshot) {
        var item = snapshot.nextBlock().item();
        int remaining = engine.getLinesUntilNextItem();
        countdown.setText(item != null ? "다음 아이템 · 지급!"
                : remaining == 0 ? "다음 아이템 · 지급 대기" : "다음 아이템까지 " + remaining + "줄");
        meter.setProgress(item == null ? 1.0 - (double) remaining / engine.getItemLineInterval() : 1);
        demo.setVisible(engine.isItemDemoEnabled());
        demo.setManaged(demo.isVisible());
        String queued = engine.demoRequestedSymbol();
        demo.setText(queued.isEmpty() ? "데모 · 숫자 키로 아이템 예약" : "데모 예약 · " + name(queued));

        card.setVisible(item != null);
        if (item != null) {
            icon.setImage(ItemPictogram.image(item.symbol()));
            name.setText(name(item.symbol()));
            String ability = item.description();
            int separator = ability.indexOf(" · ");
            description.setText(separator < 0 ? ability : ability.substring(separator + 3));
        } else {
            icon.setImage(null);
            name.setText("");
            description.setText("");
        }
        penalty.setText(snapshot.blackoutActive() ? "암전 · 현재 블록 착지까지"
                : snapshot.rotationLocked() ? "회전 잠금 · 현재 블록" : "");
        penalty.setVisible(!penalty.getText().isEmpty());
    }

    private static String name(String symbol) {
        return switch (symbol) {
            case "B" -> "암전";
            case "K" -> "회전 잠금";
            case "W" -> "무게추";
            case "E" -> "작은 폭탄";
            case "L" -> "줄 삭제";
            default -> symbol;
        };
    }
}
