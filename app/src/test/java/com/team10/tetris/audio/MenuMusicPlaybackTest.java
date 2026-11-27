package com.team10.tetris.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.List;
import org.junit.jupiter.api.*;
import javafx.application.Platform;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

@Tag("ui")
class MenuMusicPlaybackTest {
    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(20, TimeUnit.SECONDS);
    }

    @Test void suppliedMp3PlaysPausesResumesAndDisposesOnePlayer() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException alreadyStarted) { }
        CountDownLatch started = new CountDownLatch(1), progressed = new CountDownLatch(1);
        CountDownLatch paused = new CountDownLatch(1), resumed = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicReference<MediaPlayer> nativePlayer = new AtomicReference<>();
        MusicPlaylist music = fx(() -> new MusicPlaylist(List.of(MenuMusic.RESOURCE), track -> {
            created.incrementAndGet();
            var resource = MenuMusic.class.getResource(MenuMusic.RESOURCE);
            assertNotNull(resource);
            MediaPlayer player = new MediaPlayer(new Media(resource.toExternalForm()));
            player.setMute(true); // 자동 검증에서 사용자의 스피커로 음악을 내보내지 않는다.
            player.setOnPlaying(started::countDown);
            player.setOnPaused(paused::countDown);
            player.currentTimeProperty().addListener((o, oldTime, time) -> {
                if (time.toMillis() >= 150) progressed.countDown();
            });
            nativePlayer.set(player);
            return player;
        }));
        try {
            fx(() -> { music.setPlaying(true); return null; });
            assertTrue(started.await(15, TimeUnit.SECONDS), "MP3 playback did not start");
            assertTrue(progressed.await(15, TimeUnit.SECONDS), "MP3 playback time did not advance");
            fx(() -> {
                music.setPlaying(true);
                assertEquals(1, created.get(), "Menu changes must reuse the player");
                assertEquals(1, nativePlayer.get().getCycleCount());
                assertEquals(0.25, nativePlayer.get().getVolume());
                music.setPlaying(false);
                return null;
            });
            assertTrue(paused.await(10, TimeUnit.SECONDS), "Gameplay must pause menu music");
            double pauseTime = fx(() -> nativePlayer.get().getCurrentTime().toMillis());
            fx(() -> {
                nativePlayer.get().setOnPlaying(resumed::countDown);
                music.setPlaying(true);
                return null;
            });
            assertTrue(resumed.await(10, TimeUnit.SECONDS));
            fx(() -> {
                assertTrue(nativePlayer.get().getCurrentTime().toMillis() >= pauseTime - 10,
                        "Returning to a menu must not restart the track");
                music.close();
                assertEquals(MediaPlayer.Status.DISPOSED, nativePlayer.get().getStatus());
                music.setPlaying(true);
                assertEquals(1, created.get(), "Closed music must not recreate a player");
                return null;
            });
        } finally {
            fx(() -> { music.close(); return null; });
        }
    }
}
