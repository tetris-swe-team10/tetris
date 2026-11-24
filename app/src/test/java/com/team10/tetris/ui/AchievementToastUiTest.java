package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.achievement.Achievement;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Popup;
import javafx.stage.Stage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("ui")
class AchievementToastUiTest {
    private static <T> T fx(java.util.concurrent.Callable<T> action) throws Exception {
        CompletableFuture<T> done = new CompletableFuture<>();
        Platform.runLater(() -> { try { done.complete(action.call()); } catch (Throwable t) { done.completeExceptionally(t); } });
        return done.get(15, TimeUnit.SECONDS);
    }

    @Test void showsNameAndDescriptionInTheBottomRightOfTheWindowAndHides() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        Stage stage = fx(() -> { Stage s = new Stage(); s.setScene(new Scene(new StackPane(), 800, 600)); s.show(); return s; });
        try {
            Popup popup = fx(() -> AchievementToast.show(stage, Achievement.FIRST_WIN));
            fx(() -> { popup.getScene().getRoot().applyCss(); popup.getScene().getRoot().layout(); return null; });
            List<String> texts = fx(() -> popup.getContent().get(0).lookupAll(".label").stream()
                    .map(n -> ((Label) n).getText()).toList());
            assertTrue(texts.contains("도전과제 달성!"), texts.toString());
            assertTrue(texts.contains(Achievement.FIRST_WIN.title()), texts.toString());
            assertTrue(texts.contains(Achievement.FIRST_WIN.description()), texts.toString());
            assertTrue(fx(popup::isShowing));
            double right = fx(() -> popup.getX() + popup.getWidth()), bottom = fx(() -> popup.getY() + popup.getHeight());
            double stageRight = fx(() -> stage.getX() + stage.getWidth()), stageBottom = fx(() -> stage.getY() + stage.getHeight());
            assertTrue(right <= stageRight + 1 && right > stageRight - 120, "right " + right + " / " + stageRight);
            assertTrue(bottom <= stageBottom + 1 && bottom > stageBottom - 120, "bottom " + bottom + " / " + stageBottom);
            fx(() -> { popup.hide(); return null; });
        } finally {
            fx(() -> { stage.close(); return null; });
        }
    }
}
