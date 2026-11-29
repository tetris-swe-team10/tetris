package com.team10.tetris.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.media.AudioClip;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("ui")
class LandingSoundPlaybackTest {
    @Test void suppliedMp3DecodesAndPlaysMuted() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException ready) { }
        FutureTask<AudioClip> task = new FutureTask<>(() -> {
            var resource = LandingSound.class.getResource(LandingSound.RESOURCE);
            assertNotNull(resource);
            AudioClip clip = new AudioClip(resource.toExternalForm());
            clip.play(0);
            return clip;
        });
        Platform.runLater(task);
        AudioClip clip = task.get(15, TimeUnit.SECONDS);
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (!clip.isPlaying() && System.nanoTime() < deadline) Thread.sleep(10);
            assertTrue(clip.isPlaying(), "The supplied MP3 should decode and start");
        } finally { clip.stop(); }
    }
}
