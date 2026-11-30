package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;
import javafx.util.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 영상 재생기는 JavaFX 화면 요소를 만들므로 JavaFX 스레드에서 실행하는 uiTest다(:app:test에서는 툴킷이 없어 실패했다). */
@Tag("ui")
class MediaFinishClipTest {
    @Test void aNewResultScreenStopsThePreviousPlaybackWatchdog() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var first = MediaFinishClip.loadIfPresent();
            var next = MediaFinishClip.loadIfPresent();
            var firstDone = new java.util.concurrent.atomic.AtomicInteger();
            var nextDone = new java.util.concurrent.atomic.AtomicInteger();
            try {
                first.play(firstDone::incrementAndGet);
                next.play(nextDone::incrementAndGet);
                assertFalse(first.playing(), "이전 화면의 감시가 새 공유 플레이어를 중단하면 안 된다");
                assertEquals(1, firstDone.get());
                assertTrue(next.playing());
                first.skip();
                assertTrue(next.playing());
                assertEquals(0, nextDone.get());
            } finally { first.skip(); next.skip(); }
            assertEquals(1, nextDone.get());
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    @Test void staleEndNotificationCannotFinishAReplayBeforeItsOwnEnd() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var first = (MediaFinishClip) MediaFinishClip.loadIfPresent();
            var replay = (MediaFinishClip) MediaFinishClip.loadIfPresent();
            var done = new java.util.concurrent.atomic.AtomicInteger();
            var playerField = MediaFinishClip.class.getDeclaredField("player");
            var waitingField = MediaFinishClip.class.getDeclaredField("awaitingStart");
            var progressField = MediaFinishClip.class.getDeclaredField("lastTime");
            playerField.setAccessible(true);
            waitingField.setAccessible(true);
            progressField.setAccessible(true);
            try {
                first.play(() -> {});
                ((javafx.scene.media.MediaPlayer) playerField.get(first)).setMute(true);
                first.skip();
                replay.play(done::incrementAndGet);
                var player = (javafx.scene.media.MediaPlayer) playerField.get(replay);
                player.setMute(true);
                Runnable lateEnd = player.getOnEndOfMedia();
                waitingField.setBoolean(replay, false); // seek는 요청했지만 새 재생은 아직 진행하지 않은 시점
                lateEnd.run();
                assertTrue(replay.playing(), "이전 판의 종료 알림으로 새 영상을 끝내면 안 된다");
                assertEquals(0, done.get());
                progressField.set(replay, Duration.millis(250));
                lateEnd.run();
                assertTrue(replay.playing(), "새 재생이 진행됐어도 현재 위치가 끝이 아니면 무시한다");
                replay.skip();
                lateEnd.run();
                assertEquals(1, done.get(), "결과 콜백은 한 번만 실행한다");
            } finally { first.skip(); replay.skip(); }
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    @Test void recognizesTheLastFrameWithoutTreatingLoadingOrMidplayAsFinished() {
        assertTrue(MediaFinishClip.reachedEnd(Duration.seconds(10), Duration.seconds(10)));
        assertFalse(MediaFinishClip.reachedEnd(Duration.millis(9970), Duration.seconds(10)));
        assertFalse(MediaFinishClip.reachedEnd(Duration.seconds(5), Duration.seconds(10)));
        assertFalse(MediaFinishClip.reachedEnd(Duration.ZERO, Duration.seconds(10)));
        assertFalse(MediaFinishClip.reachedEnd(Duration.ZERO, Duration.millis(20)));
        assertFalse(MediaFinishClip.reachedEnd(Duration.seconds(10), Duration.UNKNOWN));
        assertFalse(MediaFinishClip.reachedEnd(Duration.seconds(10), Duration.INDEFINITE));
        assertFalse(MediaFinishClip.reachedEnd(Duration.seconds(10), null));
    }
    @Test void aPlayerExistsExactlyWhenTheClipFileIsPresent() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                boolean fileExists = MediaFinishClip.class.getResource(MediaFinishClip.RESOURCE) != null;
                assertEquals(fileExists, MediaFinishClip.loadIfPresent() != null,
                        "영상 파일이 있을 때만 재생기를 만들고, 없으면 영상 없이 결과 창만 보여 준다");
            } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
