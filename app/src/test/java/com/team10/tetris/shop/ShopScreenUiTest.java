package com.team10.tetris.shop;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.SettingsManager;
import com.team10.tetris.ui.GameView;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.image.Image;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("ui")
class ShopScreenUiTest {
    @TempDir Path temp;

    private interface Body { void run() throws Exception; }

    private static void onFx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void press(Scene scene, KeyCode code) {
        Event.fireEvent(scene.getRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void capture(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        var png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++)
            for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    private GameSettings settings() {
        return new GameSettings(new SettingsManager(temp.resolve("settings.properties")));
    }

    @Test
    void keysSelectBuyAndEquipAndEverythingIsSaved() throws Exception {
        onFx(() -> {
            GameSettings settings = settings();
            settings.updateProfile(p -> ShopRules.earn(p, 1500));
            AtomicInteger back = new AtomicInteger();
            ShopScreen shop = new ShopScreen(settings, back::incrementAndGet);
            Scene scene = new Scene(shop, 1180, 750);
            shop.applyCss();
            shop.layout();
            assertEquals(0, shop.selectedIndex());
            assertEquals("1,500점", shop.pointsLabel().getText());
            assertEquals("장착 중", shop.actionButton().getText());
            assertTrue(shop.actionButton().isDisabled());
            capture(scene, "shop");

            press(scene, KeyCode.RIGHT);
            assertEquals(1, shop.selectedIndex());
            assertEquals("구매", shop.actionButton().getText());
            ((Button) shop.lookup("#shop-item-golden-hour")).fire();
            assertEquals("구매 불가", shop.actionButton().getText());
            assertTrue(shop.actionButton().isDisabled());
            assertTrue(shop.messageLabel().getText().contains("점수가 부족"));
            assertEquals("1,500점", shop.pointsLabel().getText());

            ((Button) shop.lookup("#shop-item-crimson-dusk")).fire();
            press(scene, KeyCode.ENTER);
            assertTrue(shop.messageLabel().getText().contains("구매했습니다"));
            assertEquals("500점", shop.pointsLabel().getText());
            assertEquals("장착", shop.actionButton().getText());
            assertEquals("crimson-dusk", SkinCatalog.all().get(1).id());
            assertEquals("default", settings.getProfile().equippedBackground(), "사면 바로 끼우지는 않는다");
            press(scene, KeyCode.ENTER);
            assertEquals("crimson-dusk", settings.getProfile().equippedBackground());
            assertEquals("장착 중", shop.actionButton().getText());

            assertEquals("crimson-dusk", new GameSettings(new SettingsManager(temp.resolve("settings.properties")))
                    .getProfile().equippedBackground(), "다음 실행에도 유지");
            press(scene, KeyCode.ESCAPE);
            assertEquals(1, back.get());
        });
    }

    @Test
    void mouseButtonsBuyAndNothingSpillsPastTheDesignArea() throws Exception {
        onFx(() -> {
            GameSettings settings = settings();
            settings.updateProfile(p -> ShopRules.earn(p, 3000));
            ShopScreen shop = new ShopScreen(settings, () -> { });
            Scene scene = new Scene(shop, 1180, 750);
            shop.applyCss();
            shop.layout();
            ((Button) shop.lookup("#shop-item-midnight")).fire();
            shop.actionButton().fire();
            assertTrue(settings.getProfile().ownedSkins().contains("midnight"));
            assertEquals(2, shop.selectedIndex());

            for (int[] dimensions : new int[][] {{960, 640}, {640, 900}}) {
                Scene resized = new Scene(new ShopScreen(settings, () -> { }), dimensions[0], dimensions[1]);
                var root = resized.getRoot();
                root.applyCss();
                root.layout();
                for (String id : new String[] {"#shop-item-golden-hour", "#shop-action", "#shop-detail"}) {
                    var node = root.lookup(id);
                    var bounds = node.localToScene(node.getBoundsInLocal());
                    assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= dimensions[0] + 1, bounds.toString());
                    assertTrue(bounds.getMinY() >= 0 && bounds.getMaxY() <= dimensions[1] + 1, bounds.toString());
                }
                ((Button) root.lookup("#shop-item-midnight")).fire();
                root.layout();
                var status = root.lookup("#shop-status");
                var action = root.lookup("#shop-action");
                assertTrue(status.localToScene(status.getBoundsInLocal()).getMaxY()
                        < action.localToScene(action.getBoundsInLocal()).getMinY(),
                        "상품 상태와 버튼 사이에 여백이 있어야 한다");
                if (dimensions[0] == 640) capture(resized, "shop-portrait");
            }
        });
    }

    @Test
    void shopPreviewsAndEquippedGamesUseTheSameArtwork() throws Exception {
        onFx(() -> {
            GameSettings settings = settings();
            GameView plain = new GameView(new GameEngine(GameConfig.DEFAULT), settings);
            Scene gameScene = new Scene(plain, 1180, 750);
            assertNull(artwork(plain, "#equipped-skin-background"));

            ShopScreen shop = new ShopScreen(settings, () -> { });
            new Scene(shop, 1180, 750);
            shop.applyCss();
            shop.layout();
            assertNull(artwork(shop, "#skin-preview-default"));
            settings.updateProfile(p -> ShopRules.earn(p, 10000));

            for (Skin skin : SkinCatalog.all().stream().filter(Skin::hasCustomBackground).toList()) {
                Image preview = artwork(shop, "#skin-preview-" + skin.id());
                assertNotNull(preview, skin.id());
                assertTrue(preview.getUrl().endsWith(skin.backgroundResource()), preview.getUrl());
                assertEquals(1536, preview.getWidth());
                assertEquals(1024, preview.getHeight());
                ((Button) shop.lookup("#shop-item-" + skin.id())).fire();
                assertSame(preview, artwork(shop, "#shop-preview-artwork"));

                settings.updateProfile(p -> ShopRules.buy(p, skin.id()).profile());
                settings.updateProfile(p -> ShopRules.equip(p, skin.id()).profile());
                GameView themed = new GameView(new GameEngine(GameConfig.DEFAULT), settings);
                gameScene.setRoot(themed);
                themed.applyCss();
                themed.layout();
                assertSame(preview, artwork(themed, "#equipped-skin-background"), skin.id());
                if (skin.id().equals("midnight")) {
                    capture(gameScene, "shop-skin-midnight");
                }
            }
            gameScene.setRoot(new javafx.scene.layout.Pane());
        });
    }

    private static Image artwork(javafx.scene.Parent root, String selector) {
        Region layer = assertInstanceOf(Region.class, root.lookup(selector));
        var background = layer.getBackground();
        return background == null || background.getImages().isEmpty() ? null
                : background.getImages().getFirst().getImage();
    }
}
