package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/** 시안 크기와 가로세로 비율이 다른 창에서 시안이 왼쪽 위로 쏠리지 않고 가운데에 놓이는지. */
@Tag("ui")
class DesignStageTest {
    private static void fx(Runnable task) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> { try { task.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); } });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static double[] margins(DesignStage stage, Region mark, int width, int height) {
        Scene scene = new Scene(stage, width, height);
        stage.applyCss();
        stage.layout();
        var bounds = mark.localToScene(mark.getBoundsInLocal());
        scene.setRoot(new Pane());
        return new double[] {bounds.getMinX(), width - bounds.getMaxX(), bounds.getMinY(), height - bounds.getMaxY()};
    }

    @Test
    void aWiderWindowCentersTheDesignHorizontally() throws Exception {
        fx(() -> {
            DesignStage stage = new DesignStage();
            Region mark = new Region();
            mark.setPrefSize(960, 640);
            mark.setMinSize(960, 640);
            mark.setMaxSize(960, 640);
            stage.layer(mark);
            double[] m = margins(stage, mark, 1920, 1000);
            assertEquals(m[0], m[1], 1, "왼쪽·오른쪽 남는 폭이 같다: " + java.util.Arrays.toString(m));
            assertTrue(m[0] > 100, "가로로 남는 폭이 실제로 있다");
            assertEquals(0, m[2], 1, "세로는 꽉 찬다");
            assertEquals(0, m[3], 1);
        });
    }

    @Test
    void aTallerWindowCentersTheDesignVertically() throws Exception {
        fx(() -> {
            DesignStage stage = new DesignStage();
            Region mark = new Region();
            mark.setPrefSize(960, 640);
            mark.setMinSize(960, 640);
            mark.setMaxSize(960, 640);
            stage.layer(mark);
            double[] m = margins(stage, mark, 640, 900);
            assertEquals(m[2], m[3], 1, "위·아래 남는 높이가 같다: " + java.util.Arrays.toString(m));
            assertTrue(m[2] > 100, "세로로 남는 높이가 실제로 있다");
            assertEquals(0, m[0], 1, "가로는 꽉 찬다");
            assertEquals(0, m[1], 1);
        });
    }

    @Test
    void aWindowWithTheSameShapeFillsExactly() throws Exception {
        fx(() -> {
            DesignStage stage = new DesignStage();
            Region mark = new Region();
            mark.setPrefSize(960, 640);
            mark.setMinSize(960, 640);
            mark.setMaxSize(960, 640);
            stage.layer(mark);
            double[] m = margins(stage, mark, 1440, 960);
            for (double margin : m) assertEquals(0, margin, 1, java.util.Arrays.toString(m));
        });
    }
}
