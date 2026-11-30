package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.game.*;
import com.team10.tetris.settings.*;
import com.team10.tetris.shop.*;

@Tag("ui") @Timeout(45)
class CharacterShopUiTest {
    @TempDir Path dir;
    private static void fx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        FutureTask<Void> task = new FutureTask<>(body, null); Platform.runLater(task); task.get(35, TimeUnit.SECONDS);
    }
    private static void clear(GameEngine engine, GameView view, int rows) {
        var board = engine.getBoard();
        for (int r = 0; r < Board.HEIGHT; r++) for (int c = 0; c < Board.WIDTH; c++) board.setCell(r, c, 0);
        for (int r = Board.HEIGHT - rows; r < Board.HEIGHT; r++)
            for (int c = 0; c < Board.WIDTH; c++) if (c != 4) board.setCell(r, c, 1);
        var piece = new Tetromino(TetrominoType.I, 0, 4); piece.rotateClockwise(); engine.setCurrentBlock(piece);
        engine.hardDrop(); engine.advanceClear(300); view.redraw();
    }
    private static void capture(Scene scene, String name) {
        var image = scene.snapshot(null);
        var png = new java.awt.image.BufferedImage((int) image.getWidth(), (int) image.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++) for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        try { var target = Path.of("build", "ui-smoke", name); Files.createDirectories(target.getParent()); javax.imageio.ImageIO.write(png, "png", target.toFile()); }
        catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }
    @Test void purchaseEquipAndFourLineClearUseEachCharactersEntireImage() throws Exception {
        fx(() -> {
            var settings = new GameSettings(new SettingsManager(dir.resolve("settings.properties")));
            settings.updateProfile(p -> p.withPoints(27500));
            var shop = new ShopScreen(settings, () -> {});
            var scene = new Scene(shop, 1180, 750); shop.applyCss(); shop.layout();
            ((Button) shop.lookup("#shop-item-forest")).fire();
            var equipBackground = (Button) shop.lookup("#shop-action");
            equipBackground.fire();
            equipBackground.fire();
            ((Button) shop.lookup("#shop-characters")).fire();
            capture(scene, "character-shop.png");
            for (String id : List.of("levi", "annie", "mikasa", "hange", "eren")) {
                var card = shop.lookup("#shop-item-" + id);
                assertTrue(card.isVisible());
                var bounds = card.localToScene(card.getBoundsInLocal());
                assertTrue(bounds.getMaxX() <= 1180 && bounds.getMaxY() <= 750, "Card must stay inside the screen");
                ((Button) card).fire();
                var action = (Button) shop.lookup("#shop-action"); action.fire(); action.fire();
                assertEquals(id, settings.getProfile().equippedCharacter());
                assertEquals("forest", settings.getProfile().equippedBackground());
                var engine = new GameEngine(GameConfig.DEFAULT); var game = new GameView(engine, settings);
                scene.setRoot(game); game.applyCss(); game.layout();
                var background = (javafx.scene.layout.Region) game.lookup("#equipped-skin-background");
                assertTrue(background.getBackground().getImages().getFirst().getImage().getUrl().endsWith("/forest.png"));
                var effect = (CharacterCutIn) game.lookup("#four-line-character");
                effect.setVolumeSupplier(() -> 0);
                assertNotNull(effect.getImage()); assertFalse(effect.getImage().isError());
                assertTrue(effect.getImage().getUrl().endsWith("/" + id + ".png"));
                clear(engine, game, 4); assertTrue(effect.isVisible()); effect.advance(350);
                assertEquals(0, effect.getTranslateX(), 1e-9);
                capture(scene, "character-" + id + ".png");
                effect.advance(effect.holdDurationMs() + CharacterCutIn.SLIDE_MS); assertFalse(effect.isVisible());
                scene.setRoot(shop);
            }
            assertEquals(0, settings.getProfile().points());
            var restored = new GameSettings(new SettingsManager(dir.resolve("settings.properties"))).getProfile();
            assertEquals("eren", restored.equippedCharacter());
            assertEquals("forest", restored.equippedBackground());
            scene.setRoot(new Pane());
        });
    }
    @Test void charactersStayOutsideTheBoardThroughoutBothLayoutAnimations() throws Exception {
        fx(() -> {
            var settings = new GameSettings(new SettingsManager(dir.resolve("layout-settings.properties")));
            for (var mode : List.of(DisplayMode.WINDOWED, DisplayMode.PORTRAIT)) {
                settings.setDisplayMode(mode);
                for (String id : List.of("levi", "annie", "mikasa", "hange", "eren")) {
                    var engine = new GameEngine(GameConfig.DEFAULT);
                    var view = new GameView(engine, settings);
                    view.setSkin(SkinCatalog.find(id).orElseThrow());
                    var scene = new Scene(view, mode == DisplayMode.PORTRAIT ? 640 : 1180,
                            mode == DisplayMode.PORTRAIT ? 900 : 750);
                    view.applyCss(); view.layout();
                    var effect = (CharacterCutIn) view.lookup("#four-line-character");
                    clear(engine, view, 4);
                    for (int t = 0; t < 2700; t += 50) {
                        var picture = effect.localToScene(effect.getBoundsInLocal());
                        var board = view.getBoardCanvas().localToScene(view.getBoardCanvas().getBoundsInLocal());
                        assertFalse(picture.intersects(board), mode + " / " + id + " must not cover the board");
                        if (t == 350) {
                            assertTrue(picture.getMinX() >= 0 && picture.getMinY() >= 0);
                            assertTrue(picture.getMaxX() <= scene.getWidth() && picture.getMaxY() <= scene.getHeight());
                            if (id.equals("annie")) capture(scene, "character-layout-" + mode + ".png");
                        }
                        effect.advance(50);
                    }
                    scene.setRoot(new Pane());
                }
            }
        });
    }
    @Test void defaultUsesLeviAndAccumulatedLinesDoNotTrigger() throws Exception {
        fx(() -> {
            var settings = new GameSettings(new SettingsManager(dir.resolve("settings.properties")));
            var engine = new GameEngine(GameConfig.DEFAULT); var view = new GameView(engine, settings);
            var effect = (CharacterCutIn) view.lookup("#four-line-character");
            effect.setVolumeSupplier(() -> 0);
            clear(engine, view, 4); assertTrue(effect.isVisible());
            assertTrue(effect.getImage().getUrl().endsWith("levi.png"));
            assertEquals(2824, effect.holdDurationMs(), "기본 캐릭터도 리바이 대사와 연결된다");
            effect.dismiss();
            view.setSkin(SkinCatalog.find("annie").orElseThrow());
            clear(engine, view, 2); assertFalse(effect.isVisible());
            clear(engine, view, 2); assertFalse(effect.isVisible(), "Two separate doubles must not count as one Tetris");
        });
    }

    @Test void failedPurchaseSaveDoesNotChargeOrGrantTheCharacter() throws Exception {
        fx(() -> {
            var settings = new GameSettings(new SettingsManager(dir.resolve("settings.properties")));
            settings.updateProfile(p -> p.withPoints(5000));
            var before = settings.getProfile();
            try {
                Files.move(dir.resolve("profile.properties"), dir.resolve("profile.backup"));
                Files.createDirectory(dir.resolve("profile.properties"));
                Files.writeString(dir.resolve("profile.properties/blocker"), "blocked");
            } catch (java.io.IOException failure) { throw new AssertionError(failure); }
            var shop = new ShopScreen(settings, () -> {}); var scene = new Scene(shop, 1180, 750);
            shop.applyCss(); shop.layout(); ((Button) shop.lookup("#shop-characters")).fire();
            ((Button) shop.lookup("#shop-action")).fire();
            assertEquals(before, settings.getProfile());
            assertTrue(((javafx.scene.control.Label) shop.lookup("#shop-message")).getText().contains("저장하지 못했습니다"));
            scene.setRoot(new Pane());
        });
    }
}
