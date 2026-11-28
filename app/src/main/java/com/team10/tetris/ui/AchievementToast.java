package com.team10.tetris.ui;

import com.team10.tetris.achievement.Achievement;
import java.util.List;
import java.util.Objects;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;

/** 도전과제를 달성하면 창의 오른쪽 아래에 잠깐 나타나는 작은 알림. */
public final class AchievementToast {
    private static final double MARGIN = 24;
    private static final Duration FADE = Duration.millis(300);
    private static final Duration STAY = Duration.seconds(3.5);

    private AchievementToast() { }

    /** 여러 개를 한꺼번에 달성하면 하나씩 차례로 보여 준다. */
    public static void showAll(Window owner, List<Achievement> achievements) {
        if (achievements.isEmpty()) return;
        Popup popup = show(owner, achievements.get(0));
        List<Achievement> rest = achievements.subList(1, achievements.size());
        popup.setOnHidden(event -> showAll(owner, rest));
    }

    public static Popup show(Window owner, Achievement achievement) {
        Objects.requireNonNull(owner);
        Label mark = new Label("★");
        mark.getStyleClass().add("achievement-mark");
        Label head = new Label("도전과제 달성!");
        head.getStyleClass().add("achievement-head");
        Label name = new Label(achievement.title());
        name.getStyleClass().add("achievement-name");
        Label description = new Label(achievement.description());
        description.getStyleClass().add("achievement-description");
        HBox card = new HBox(14, mark, new VBox(2, head, name, description));
        card.getStyleClass().add("achievement-toast");
        card.getStylesheets().add(Objects.requireNonNull(AchievementToast.class.getResource(
                "/com/team10/tetris/achievement-toast.css")).toExternalForm());
        card.setPrefSize(360, 96);
        card.setMinSize(360, 96);
        card.setMaxSize(360, 96);
        AppFonts.apply(card);
        GameView.applyV13Fonts(card);

        Popup popup = new Popup();
        popup.getContent().add(card);
        popup.setAnchorLocation(PopupWindow.AnchorLocation.WINDOW_BOTTOM_RIGHT);
        card.setOpacity(0);
        popup.show(owner, owner.getX() + owner.getWidth() - MARGIN, owner.getY() + owner.getHeight() - MARGIN);

        FadeTransition in = new FadeTransition(FADE, card);
        in.setToValue(1);
        FadeTransition out = new FadeTransition(FADE, card);
        out.setToValue(0);
        SequentialTransition life = new SequentialTransition(in, new PauseTransition(STAY), out);
        life.setOnFinished(event -> popup.hide());
        life.play();
        return popup;
    }
}
