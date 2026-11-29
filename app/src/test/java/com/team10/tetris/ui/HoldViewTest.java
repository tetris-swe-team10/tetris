package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.game.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("ui")
class HoldViewTest {
    @Test void cKeyHoldsTheBlockAndASecondPressIsIgnoredUntilTheNextBlock() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                var queue = new java.util.ArrayDeque<>(java.util.List.of(TetrominoType.O, TetrominoType.I, TetrominoType.S));
                GameEngine engine = new GameEngine(new Board(), new Tetromino(TetrominoType.T, 0, 3), GameConfig.DEFAULT,
                        () -> new Tetromino(queue.isEmpty() ? TetrominoType.O : queue.poll(), 0, 3), new StandardScoringPolicy());
                GameView view = new GameView(engine);
                Scene scene = new Scene(view, 960, 640);
                view.applyCss(); view.layout();
                view.fireEvent(press(KeyCode.C));
                assertNull(engine.getHoldBlock(), "보관 칸은 비어 있다");
                assertEquals(TetrominoType.O, engine.getCurrentBlock().getType());
                assertEquals(TetrominoType.T, engine.getNextBlock().getType(), "현재 블록이 NEXT로 돌아간다");
                view.fireEvent(press(KeyCode.C));
                assertEquals(TetrominoType.O, engine.getCurrentBlock().getType(), "연속 보관은 무시");
                assertTrue(engine.isHoldUsed());
                view.redraw();
                scene.setRoot(new StackPane());
            } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static KeyEvent press(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }
}
