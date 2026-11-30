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
