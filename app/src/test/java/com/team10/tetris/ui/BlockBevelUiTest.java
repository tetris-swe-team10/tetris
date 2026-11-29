package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javafx.application.Platform;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** V13 블록의 입체 테두리: 윗·왼쪽은 밝고 아래·오른쪽은 어둡고, 가운데 색과 작은 칸은 그대로다. */
@Tag("ui")
class BlockBevelUiTest {
    private static double brightness(Color c) { return 0.299 * c.getRed() + 0.587 * c.getGreen() + 0.114 * c.getBlue(); }

    @Test
    void edgesAreLightOnTopLeftAndDarkOnBottomRightWhileTheCenterKeepsTheFill() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                Color fill = Color.web("#3a6fd0");
                Canvas canvas = new Canvas(64, 64);
                SnapshotParameters params = new SnapshotParameters();
                params.setFill(Color.BLACK);
                CanvasBoardRenderer.drawSwatch(canvas.getGraphicsContext2D(), 0, 0, 40, BlockStyle.plain(fill));
                var reader = canvas.snapshot(params, null).getPixelReader();
                Color top = reader.getColor(20, 3), left = reader.getColor(3, 20);
                Color bottom = reader.getColor(20, 37), right = reader.getColor(37, 20);
                Color center = reader.getColor(20, 20);
                assertEquals(brightness(fill), brightness(center), 0.01, "가운데는 채우기 색 그대로");
                assertTrue(brightness(top) > brightness(fill) + 0.05, "윗면은 밝다");
                assertTrue(brightness(left) > brightness(fill) + 0.05, "왼쪽은 밝다");
                assertTrue(brightness(bottom) < brightness(fill) - 0.05, "아랫면은 어둡다");
                assertTrue(brightness(right) < brightness(fill) - 0.05, "오른쪽은 어둡다");

                // 무늬(색맹 모드)가 있는 칸에도 입체 테두리가 얹힌다(무늬 선이 지나지 않는 가장자리에서 확인)
                Canvas patterned = new Canvas(64, 64);
                CanvasBoardRenderer.drawSwatch(patterned.getGraphicsContext2D(), 0, 0, 40,
                        new BlockStyle(fill, BlockPattern.HORIZONTAL_LINES, Color.WHITE));
                var patternedPixels = patterned.snapshot(params, null).getPixelReader();
                assertTrue(brightness(patternedPixels.getColor(20, 3)) > brightness(fill) + 0.05, "무늬 칸의 윗면도 밝다");
                assertTrue(brightness(patternedPixels.getColor(20, 37)) < brightness(fill) - 0.05, "무늬 칸의 아랫면도 어둡다");

                // 아주 작은 칸은 입체 테두리를 생략한다
                CanvasBoardRenderer.drawSwatch(canvas.getGraphicsContext2D(), 44, 44, 5, BlockStyle.plain(fill));
                assertEquals(brightness(fill), brightness(canvas.snapshot(params, null).getPixelReader().getColor(46, 46)), 0.05,
                        "너무 작은 칸은 입체 테두리를 생략한다");
            } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
