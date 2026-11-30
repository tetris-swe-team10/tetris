package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import com.team10.tetris.game.*;

@Tag("ui")
class CharacterCutInTest {
    private static void clear(GameEngine engine, GameView view, int rows) {
        Board board = engine.getBoard();
        for (int r = 0; r < Board.HEIGHT; r++)
            for (int c = 0; c < Board.WIDTH; c++) board.setCell(r, c, 0);
        for (int r = Board.HEIGHT - rows; r < Board.HEIGHT; r++)
            for (int c = 0; c < Board.WIDTH; c++) if (c != 4) board.setCell(r, c, 1);
        Tetromino piece = new Tetromino(TetrominoType.I, 0, 4);
        piece.rotateClockwise();
        engine.setCurrentBlock(piece);
        engine.hardDrop();
        engine.advanceClear(300);
        view.redraw();
    }

    private static void fx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException ready) { }
        FutureTask<Void> task = new FutureTask<>(body, null);
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    @Test void slidesInHoldsForTwoSecondsAndSlidesOut() throws Exception {
        fx(() -> {
            CharacterCutIn effect = new CharacterCutIn();
            assertFalse(effect.getImage().isError());
            assertFalse(effect.isVisible());
            assertTrue(effect.isMouseTransparent());
            effect.play();
            assertTrue(effect.getLayoutX() + effect.getTranslateX() + effect.getFitWidth() <= 0);
            effect.advance(175);
            assertTrue(effect.getTranslateX() < 0 && effect.getTranslateX() > -336);
            effect.advance(175);
            assertEquals(0, effect.getTranslateX(), 1e-9);
            effect.advance(1999);
            assertTrue(effect.isVisible());
            assertEquals(0, effect.getTranslateX(), 1e-9);
            effect.advance(1);
            assertEquals(0, effect.getTranslateX(), 1e-9);
            effect.advance(175);
            assertTrue(effect.getTranslateX() < 0);
            effect.advance(175);
            assertFalse(effect.isVisible());
            effect.play();
            assertTrue(effect.isVisible());
            assertEquals(-336, effect.getTranslateX());
        });
    }

    @Test void inPortraitItSlidesInFromTheRightAndIsMirrored() throws Exception {
        fx(() -> {
            CharacterCutIn effect = new CharacterCutIn();
            assertEquals(1, effect.getScaleX(), "가로 화면은 원래 방향");
            effect.layoutFor(true);
            assertEquals(-1, effect.getScaleX(), "세로 화면은 좌우 반전");
            effect.play();
            assertTrue(effect.getLayoutX() + effect.getTranslateX() >= 640, "시작 때 화면 오른쪽 밖에 있다");
            effect.advance(175);
            assertTrue(effect.getTranslateX() > 0, "오른쪽에서 들어오는 중");
            effect.advance(175);
            assertEquals(0, effect.getTranslateX(), 1e-9);
            assertTrue(effect.getLayoutX() + effect.getFitWidth() <= 640, "세로 화면 안에 다 들어온다");
            effect.advance(2000);
            effect.advance(175);
            assertTrue(effect.getTranslateX() > 0, "나갈 때도 오른쪽으로");
            effect.advance(175);
            assertFalse(effect.isVisible());
            effect.layoutFor(false);
            assertEquals(1, effect.getScaleX(), "가로로 돌아오면 반전을 푼다");
        });
    }

    @Test void aSingleFourLineClearTriggersInBothSoloModes() throws Exception {
        fx(() -> {
            GameEngine engine = new GameEngine(GameConfig.DEFAULT);
            GameView view = new GameView(engine);
            view.setSkin(com.team10.tetris.shop.SkinCatalog.find("levi").orElseThrow());
            CharacterCutIn effect = (CharacterCutIn) view.lookup("#four-line-character");
            assertNotNull(effect);
            clear(engine, view, 2);
            clear(engine, view, 2);
            assertEquals(4, engine.getTotalClearedLines());
            assertFalse(effect.isVisible(), "Accumulated 2+2 lines must not trigger");
            clear(engine, view, 4);
            assertTrue(effect.isVisible());
            effect.advance(350);
            view.redraw();
            assertEquals(0, effect.getTranslateX(), 1e-9, "Redraw must not restart the entrance");
            javafx.scene.Scene scene = new javafx.scene.Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            var image = scene.snapshot(null);
            var png = new java.awt.image.BufferedImage(960, 640, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 640; y++)
                for (int x = 0; x < 960; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            try {
                var out = java.nio.file.Path.of("build", "ui-smoke", "levi-cut-in.png");
                java.nio.file.Files.createDirectories(out.getParent());
                javax.imageio.ImageIO.write(png, "png", out.toFile());
            } catch (java.io.IOException failure) { throw new AssertionError(failure); }
            scene.setRoot(new javafx.scene.layout.Pane());
            effect.advance(2350);
            view.redraw();
            assertFalse(effect.isVisible(), "The same clear must not trigger twice");
            clear(engine, view, 4);
            assertTrue(effect.isVisible(), "A later four-line clear triggers again");

            GameEngine items = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
            GameView itemView = new GameView(items);
            itemView.setSkin(com.team10.tetris.shop.SkinCatalog.DEFAULT);
            CharacterCutIn itemEffect = (CharacterCutIn) itemView.lookup("#four-line-character");
            assertNotNull(itemEffect);
            assertNotNull(itemEffect.getImage());
            clear(items, itemView, 4);
            assertEquals(4, items.getTotalClearedLines());
            assertTrue(itemEffect.isVisible());
        });
    }
}
