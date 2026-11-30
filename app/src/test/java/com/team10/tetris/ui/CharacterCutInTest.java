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
    private static javafx.scene.media.MediaPlayer playerOf(CharacterCutIn effect) {
        try {
            var field = CharacterCutIn.class.getDeclaredField("player");
            field.setAccessible(true);
            return (javafx.scene.media.MediaPlayer)field.get(effect);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    @Test void resumingVoiceUsesTheCurrentVolumeIncludingMute() throws Exception {
        fx(() -> {
            CharacterCutIn effect = new CharacterCutIn();
            var percent = new java.util.concurrent.atomic.AtomicInteger(100);
            effect.setVolumeSupplier(percent::get);
            try {
                effect.play();
                var player = playerOf(effect);
                assertNotNull(player, "음량이 양수면 실제 MediaPlayer를 생성한다");
                player.setMute(true);
                assertEquals(1, player.getVolume(), 1e-9);
                effect.setPlaybackPaused(true);
                percent.set(0);
                effect.setPlaybackPaused(false);
                assertEquals(0, player.getVolume(), 1e-9, "설정에서 음소거 후 재개");
                effect.setPlaybackPaused(true);
                percent.set(70);
                effect.setPlaybackPaused(false);
                assertEquals(.7, player.getVolume(), 1e-9, "새 음량으로 재개");
            } finally { effect.dismiss(); }
        });
    }

    @Test void leavingThroughSettingsDisposesThePausedVoice() throws Exception {
        fx(() -> {
            GameView view = new GameView(new GameEngine(GameConfig.DEFAULT));
            view.setSkin(com.team10.tetris.shop.SkinCatalog.find("hange").orElseThrow());
            var scene = new javafx.scene.Scene(view, 960, 640);
            var homes = new java.util.concurrent.atomic.AtomicInteger();
            view.setOnMainMenuRequested(() -> {
                homes.incrementAndGet();
                scene.setRoot(new javafx.scene.layout.Pane());
            });
            view.setOnSettingsRequested(() -> {});
            var effect = (CharacterCutIn)view.lookup("#four-line-character");
            try {
                clear(view.getEngine(), view, 4);
                var player = playerOf(effect);
                assertNotNull(player);
                player.setMute(true);
                for (var key : new javafx.scene.input.KeyCode[] {
                        javafx.scene.input.KeyCode.ESCAPE, javafx.scene.input.KeyCode.DOWN,
                        javafx.scene.input.KeyCode.ENTER}) {
                    view.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                            "", "", key, false, false, false, false));
                }
                assertTrue(view.getEngine().isPaused());
                scene.setRoot(new javafx.scene.layout.Pane());
                assertSame(player, playerOf(effect), "설정으로 잠시 이동할 때는 해제하지 않는다");
                scene.setRoot(view);
                view.exitToMainMenu();
                assertEquals(1, homes.get());
                assertNull(playerOf(effect));
                assertEquals(javafx.scene.media.MediaPlayer.Status.DISPOSED, player.getStatus());
                assertFalse(effect.isVisible());
            } finally {
                effect.dismiss();
                scene.setRoot(new javafx.scene.layout.Pane());
            }
        });
    }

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

    @Test void slidesInHoldsForVoicePlusOneSecondAndSlidesOut() throws Exception {
        fx(() -> {
            CharacterCutIn effect = new CharacterCutIn();
            effect.setVolumeSupplier(() -> 0);
            assertFalse(effect.getImage().isError());
            assertFalse(effect.isVisible());
            assertTrue(effect.isMouseTransparent());
            effect.play();
            assertTrue(effect.getLayoutX() + effect.getTranslateX() + effect.getFitWidth() <= 0);
            effect.advance(175);
            assertTrue(effect.getTranslateX() < 0 && effect.getTranslateX() > -336);
            effect.advance(175);
            assertEquals(0, effect.getTranslateX(), 1e-9);
            assertEquals(2824, effect.holdDurationMs());
            effect.advance(effect.holdDurationMs() - 1);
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
            effect.setVolumeSupplier(() -> 0);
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
            effect.advance(effect.holdDurationMs());
            effect.advance(175);
            assertTrue(effect.getTranslateX() > 0, "나갈 때도 오른쪽으로");
            effect.advance(175);
            assertFalse(effect.isVisible());
            effect.layoutFor(false);
            assertEquals(1, effect.getScaleX(), "가로로 돌아오면 반전을 푼다");
        });
    }

    @Test void aSingleClearOfAtLeastFourLinesTriggersInNormalAndItemModes() throws Exception {
        fx(() -> {
            GameEngine engine = new GameEngine(GameConfig.DEFAULT);
            GameView view = new GameView(engine);
            view.setSkin(com.team10.tetris.shop.SkinCatalog.find("levi").orElseThrow());
            CharacterCutIn effect = (CharacterCutIn) view.lookup("#four-line-character");
            assertNotNull(effect);
            effect.setVolumeSupplier(() -> 0);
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
            effect.advance(effect.holdDurationMs() + CharacterCutIn.SLIDE_MS);
            view.redraw();
            assertFalse(effect.isVisible(), "The same clear must not trigger twice");
            clear(engine, view, 4);
            assertTrue(effect.isVisible(), "A later four-line clear triggers again");

            GameEngine items = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
            GameView itemView = new GameView(items);
            itemView.setSkin(com.team10.tetris.shop.SkinCatalog.find("eren").orElseThrow());
            CharacterCutIn itemEffect = (CharacterCutIn) itemView.lookup("#four-line-character");
            itemEffect.setVolumeSupplier(() -> 0);
            clear(items, itemView, 2);
            clear(items, itemView, 2);
            assertFalse(itemEffect.isVisible());
            clear(items, itemView, 4);
            assertEquals(8, items.getTotalClearedLines());
            assertTrue(itemEffect.isVisible());
            assertTrue(itemEffect.getImage().getUrl().endsWith("eren.png"));
        });
    }

    @Test void everyCharacterUsesItsOwnDialogueLengthAndRetriggerRestarts() throws Exception {
        fx(() -> {
            for (var skin : com.team10.tetris.shop.SkinCatalog.all()) {
                if (skin.characterImage() == null) continue;
                CharacterCutIn effect = new CharacterCutIn(skin.characterImage());
                effect.setVolumeSupplier(() -> 0);
                var voice = com.team10.tetris.audio.CharacterVoice.forImage(skin.characterImage());
                assertNotNull(voice, skin.name());
                assertEquals(voice.durationMs() + 1000, effect.holdDurationMs());
                effect.play();
                effect.advance(CharacterCutIn.SLIDE_MS + effect.holdDurationMs() - 1);
                assertEquals(0, effect.getTranslateX(), 1e-9);
                effect.play();
                assertTrue(effect.isVisible());
                assertNotEquals(0, effect.getTranslateX());
                effect.advance(2 * CharacterCutIn.SLIDE_MS + effect.holdDurationMs());
                assertFalse(effect.isVisible());
            }
        });
    }

    @Test void multiModeTriggersOnlyForMySingleFourLineClearAndStopsWhenLeaving() throws Exception {
        fx(() -> {
            var config = com.team10.tetris.game.versus.VersusConfig.of(
                    com.team10.tetris.game.versus.VersusRule.NORMAL, Difficulty.NORMAL);
            var players = java.util.List.of(
                    new com.team10.tetris.multi.MultiProtocol.PlayerInfo(0, "ME", true, true, true),
                    new com.team10.tetris.multi.MultiProtocol.PlayerInfo(1, "P1", false, true, true),
                    new com.team10.tetris.multi.MultiProtocol.PlayerInfo(2, "P2", false, true, true));
            var channel = new com.team10.tetris.net.FakeConnectionChannel();
            GameEngine engine = com.team10.tetris.p2p.P2pMatch.engineFor(config);
            var match = new com.team10.tetris.multi.MultiMatch(channel, 0,
                    new com.team10.tetris.multi.MultiProtocol.MatchStart(config, players), engine);
            match.install();
            var view = new com.team10.tetris.multi.MultiGameView(match, new CanvasBoardRenderer(),
                    com.team10.tetris.input.GameKeyBindings.defaults(), () -> {}, () -> {});
            view.setEffectVolume(() -> 0);
            view.setCharacterSkin(com.team10.tetris.shop.SkinCatalog.find("hange").orElseThrow());
            var scene = new javafx.scene.Scene(view, 640, 900);
            view.applyCss(); view.layout(); view.applyCss(); view.layout();
            CharacterCutIn effect = (CharacterCutIn)view.lookup("#four-line-character");
            for (int rows : new int[] {2, 2, 4}) {
                Board board = engine.getBoard();
                for (int r = 0; r < Board.HEIGHT; r++)
                    for (int c = 0; c < Board.WIDTH; c++) board.setCell(r, c, 0);
                for (int r = Board.HEIGHT - rows; r < Board.HEIGHT; r++)
                    for (int c = 1; c < Board.WIDTH; c++) board.setCell(r, c, 1);
                var piece = new Tetromino(TetrominoType.I, 0, 0);
                piece.rotateClockwise(); engine.setCurrentBlock(piece);
                engine.hardDrop(); engine.advanceClear(300); view.redraw();
                assertEquals(rows == 4, effect.isVisible());
            }
            assertTrue(effect.getImage().getUrl().endsWith("hange.png"));
            var clip = (javafx.scene.shape.Rectangle)effect.getParent().getClip();
            assertNotNull(clip);
            assertEquals(640, clip.getWidth());
            assertEquals(900, clip.getHeight());
            effect.advance(350);
            view.redraw();
            assertEquals(0, effect.getTranslateX(), 1e-9);
            var bounds = effect.localToScene(effect.getBoundsInLocal());
            assertTrue(bounds.getMaxY() <= 900);
            CharacterCutIn solo = new CharacterCutIn(null);
            solo.layoutFor(true);
            assertEquals(solo.getFitWidth(), effect.getFitWidth(), "1인 세로 화면과 같은 크기");
            assertEquals(solo.getLayoutY(), effect.getLayoutY(), "1인 세로 화면과 같은 자리");
            view.resize(960, 640); view.layout();
            assertEquals(960, clip.getWidth(), "가로 전환 시 클립도 갱신한다");
            assertEquals(640, clip.getHeight());
            scene.setRoot(new javafx.scene.layout.Pane());
            assertFalse(effect.isVisible());
        });
    }
}
