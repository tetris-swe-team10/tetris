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
            assertEquals(SkinCatalog.all().size(), shop.actionButtons().size());
            assertEquals(0, shop.selectedIndex(), "처음에는 장착 중인 스킨(기본)이 선택돼 있다");
            assertEquals("1500", shop.pointsLabel().getText());
            assertEquals("장착 중", shop.actionButtons().get(0).getText());
            assertTrue(shop.actionButtons().get(0).isDisabled());
            assertEquals("구매", shop.actionButtons().get(1).getText());
            capture(scene, "shop");

            press(scene, KeyCode.RIGHT);
            assertEquals(1, shop.selectedIndex());
            press(scene, KeyCode.LEFT);
            press(scene, KeyCode.LEFT);
            assertEquals(SkinCatalog.all().size() - 1, shop.selectedIndex(), "맨 앞에서 ←는 맨 뒤로");
            press(scene, KeyCode.ENTER);
            assertTrue(shop.messageLabel().getText().contains("점수가 부족"), "황금 노을(4000)은 1500점으로 못 산다");
            assertEquals("1500", shop.pointsLabel().getText());

            press(scene, KeyCode.RIGHT); // 맨 앞(기본)으로
            press(scene, KeyCode.RIGHT); // 붉은 노을(1000)
            press(scene, KeyCode.ENTER);
            assertTrue(shop.messageLabel().getText().contains("샀어요"));
            assertEquals("500", shop.pointsLabel().getText());
            assertEquals("장착", shop.actionButtons().get(1).getText(), "산 뒤에는 장착 버튼");
            assertEquals("crimson-dusk", SkinCatalog.all().get(1).id());
            assertEquals("default", settings.getProfile().equippedSkin(), "사면 바로 끼우지는 않는다");
            press(scene, KeyCode.ENTER);
            assertEquals("crimson-dusk", settings.getProfile().equippedSkin());
            assertEquals("장착 중", shop.actionButtons().get(1).getText());

            assertEquals("crimson-dusk", new GameSettings(new SettingsManager(temp.resolve("settings.properties")))
                    .getProfile().equippedSkin(), "다음 실행에도 유지");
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
            shop.actionButtons().get(2).fire();
            assertTrue(settings.getProfile().ownedSkins().contains(SkinCatalog.all().get(2).id()));
            assertEquals(2, shop.selectedIndex(), "누른 카드가 선택된다");
            // 카드 5장이 시안 가로(1180) 안에 모두 들어간다.
            for (var button : shop.actionButtons()) {
                var bounds = button.localToScene(button.getBoundsInLocal());
                assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= 1180, "가로: " + bounds);
                assertTrue(bounds.getMinY() >= 0 && bounds.getMaxY() <= 750, "세로: " + bounds);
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
            assertNull(artwork(shop, "#skin-preview-default"));
            settings.updateProfile(p -> ShopRules.earn(p, 10000));

            for (Skin skin : SkinCatalog.all().subList(1, SkinCatalog.all().size())) {
                Image preview = artwork(shop, "#skin-preview-" + skin.id());
                assertNotNull(preview, skin.id());
                assertTrue(preview.getUrl().endsWith(skin.backgroundResource()), preview.getUrl());
                assertEquals(1536, preview.getWidth());
                assertEquals(1024, preview.getHeight());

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
