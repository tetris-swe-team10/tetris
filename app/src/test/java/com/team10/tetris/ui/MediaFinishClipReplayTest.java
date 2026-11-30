package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.media.MediaPlayer;
import javafx.stage.Stage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("ui")
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "TETRIS_MEDIA_REPLAY_TEST", matches = "1")
class MediaFinishClipReplayTest {
    @Test void twoNewResultScreensReplayTheSameRealPlayerToTheEnd() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        var finished = new CountDownLatch(1);
        var failure = new AtomicReference<Throwable>();
        var aborted = new AtomicBoolean();
        var stageRef = new AtomicReference<Stage>();
        var clipRef = new AtomicReference<FinishClip>();
        var previous = new AtomicReference<MediaPlayer>();
        Runnable[] next = new Runnable[1];
        var round = new AtomicInteger();
        next[0] = () -> {
            if (aborted.get()) return;
            try {
                var clip = (MediaFinishClip) MediaFinishClip.loadIfPresent();
                clipRef.set(clip);
                Stage stage = stageRef.get();
                if (stage == null) { stage = new Stage(); stageRef.set(stage); }
                stage.setScene(new Scene(new StackPane(clip.view()), 960, 640));
                stage.show();
                long started = System.nanoTime();
                var playerRef = new AtomicReference<MediaPlayer>();
                var sawBeginning = new AtomicBoolean();
                clip.play(() -> {
                    if (aborted.get()) return;
                    try {
                        var player = playerRef.get();
                        assertNotNull(player, "영상 준비 중 동기적으로 종료하면 안 된다");
                        double total = player.getTotalDuration().toMillis();
                        double elapsed = (System.nanoTime() - started) / 1_000_000.0;
                        assertTrue(total > 1000);
                        assertTrue(sawBeginning.get(), "재사용 영상이 시작 부분부터 진행해야 한다");
                        assertNotEquals(MediaPlayer.Status.DISPOSED, player.getStatus(), "오류·정지 fallback으로 종료하면 안 된다");
                        assertNull(player.getError());
                        assertTrue(elapsed >= 1000, "즉시 종료: " + elapsed + " / " + total);
                        System.out.println("real replay " + (round.get() + 1) + ": " + elapsed + "ms / " + total + "ms");
                        if (round.incrementAndGet() == 2) finished.countDown();
                        else Platform.runLater(next[0]);
                    } catch (Throwable error) { failure.set(error); finished.countDown(); }
                });
                var field = MediaFinishClip.class.getDeclaredField("player");
                field.setAccessible(true);
                var player = (MediaPlayer) field.get(clip);
                assertNotNull(player);
                playerRef.set(player);
                player.currentTimeProperty().addListener((o, before, after) -> {
                    if (after.toMillis() > 0 && after.toMillis() < 1000) sawBeginning.set(true);
                });
                player.setMute(true);
                if (previous.get() != null) assertSame(previous.get(), player, "새 결과 화면도 같은 재생기를 사용한다");
                previous.set(player);
            } catch (Throwable error) { failure.set(error); finished.countDown(); }
        };
        Platform.runLater(next[0]);
        try {
            assertTrue(finished.await(45, TimeUnit.SECONDS));
            if (failure.get() != null) throw new AssertionError(failure.get());
            assertEquals(2, round.get());
        } finally {
            aborted.set(true);
            Platform.runLater(() -> {
                if (clipRef.get() != null) clipRef.get().skip();
                if (stageRef.get() != null) stageRef.get().close();
            });
        }
    }
}
