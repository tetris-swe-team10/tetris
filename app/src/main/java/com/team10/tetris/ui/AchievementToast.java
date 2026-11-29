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
        return showCard(owner, "★", "도전과제 달성!", achievement.title(), achievement.description(), 0);
    }

    /** 게임이 끝나 점수를 쌓았을 때 같은 모양의 작은 알림을 띄운다. 0 이하면 아무것도 하지 않는다. */
    public static void showPoints(Window owner, int points) {
        if (points <= 0) return;
        // 같은 때 뜨는 도전과제 알림(오른쪽 아래)과 겹치지 않게 그 위에 쌓는다.
        showCard(owner, "◆", "점수 적립!", "+" + points + "점", "상점에서 스킨을 살 수 있어요.", 96 + 12);
    }

    private static Popup showCard(Window owner, String markText, String headText, String nameText, String descriptionText,
            double liftPx) {
        Objects.requireNonNull(owner);
        Label mark = new Label(markText);
        mark.getStyleClass().add("achievement-mark");
        Label head = new Label(headText);
        head.getStyleClass().add("achievement-head");
        Label name = new Label(nameText);
        name.getStyleClass().add("achievement-name");
        Label description = new Label(descriptionText);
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
        popup.show(owner, owner.getX() + owner.getWidth() - MARGIN, owner.getY() + owner.getHeight() - MARGIN - liftPx);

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
