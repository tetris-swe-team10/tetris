package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.achievement.Achievement;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** V13 도전과제 알림(5-4)과 대전 종료 영상 덮개(6-1: 건너뛰기 안내·진행 막대). */
@Tag("ui")
class V13OverlaysTest {
    private static void fx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable error) { failure.set(error); } finally { done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test void achievementToastIsTheV13CardWithTheNewFonts() throws Exception {
        fx(() -> {
            Stage stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 640, 480));
            stage.show();
            try {
                var popup = AchievementToast.show(stage, Achievement.values()[0]);
                var card = (javafx.scene.layout.HBox) popup.getContent().get(0);
                card.applyCss(); card.layout();
                assertEquals(360, card.getPrefWidth());
                assertEquals(96, card.getPrefHeight());
                assertEquals(AppFonts.HEADING_FAMILY, ((Label) card.lookup(".achievement-name")).getFont().getFamily());
                assertEquals(52, ((Label) card.lookup(".achievement-mark")).getMinWidth());
                popup.hide();
            } finally { stage.close(); }
        });
    }

    @Test void finishClipShowsTheSkipHintAndProgressBar() throws Exception {
        fx(() -> {
            FinishClip clip = MediaFinishClip.loadIfPresent();
            assertNotNull(clip, "시연 영상이 들어 있다");
            var view = clip.view();
            new Scene(view, 1180, 750);
            view.applyCss(); view.layout();
            assertEquals(3, view.lookupAll(".v13-key").size(), "Enter · Esc · Space 안내");
            assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label) n).getText().equals("건너뛰기")));
        });
    }
}
