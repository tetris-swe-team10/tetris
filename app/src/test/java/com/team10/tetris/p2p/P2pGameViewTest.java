package com.team10.tetris.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.game.versus.VersusResult;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.SettingsManager;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** P2P 게임 화면: 두 보드, 키 조작, 결과 → 대기실/첫 화면, 창 크기. 캡처는 build/ui-smoke/p2p-game-*.png */
@Tag("ui")
class P2pGameViewTest {

    /** 장면 좌표를 640×900 시안 좌표로 바꾼다. Stage가 화면 높이에 맞춰 시안을 줄이고 가운데 놓아도 같은 값이 나온다. */
    static javafx.geometry.Bounds d(Node view, javafx.geometry.Bounds b) {
        var root = (javafx.scene.layout.Region) view.getScene().getRoot();
        double s = Math.min(root.getWidth() / 640, root.getHeight() / 900);
        double ox = (root.getWidth() - 640 * s) / 2, oy = (root.getHeight() - 900 * s) / 2;
        return new javafx.geometry.BoundingBox((b.getMinX() - ox) / s, (b.getMinY() - oy) / s, b.getWidth() / s, b.getHeight() / s);
    }

    private interface Body {
        void run() throws Exception;
    }

    private static void onFx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                body.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void press(Scene scene, KeyCode code) {
        Node target = scene.getFocusOwner() == null ? scene.getRoot() : scene.getFocusOwner();
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", code, false, false, false, false));
    }

    private static void capture(Scene scene, String name) throws Exception {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        BufferedImage png = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/p2p-game-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    private static List<String> labels(Parent root) {
        return root.lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
    }

    private static GameSettings settings() throws Exception {
        return new GameSettings(new SettingsManager(
                Files.createTempDirectory("p2p-settings").resolve("settings.properties")));
    }

    /** 결과 화면의 [대기실로] 버튼. */
    private static Button lobbyButton(Parent root) {
        return (Button) root.lookupAll(".button").stream()
                .filter(n -> ((Button) n).getText().replaceFirst("^▶ ", "").equals("대기실로")).findFirst().orElseThrow();
    }

    /** 버튼 가운데를 마우스로 누르면 버튼이 받는지: 그 자리에서 맨 위에 닿는 노드가 버튼(또는 그 안의 글자)이어야 한다. */
    private static void assertClickable(Button button) {
        javafx.geometry.Bounds b = button.localToScene(button.getBoundsInLocal());
        Node hit = topmost(button.getScene().getRoot(), b.getCenterX(), b.getCenterY());
        for (Node n = hit; n != null; n = n.getParent()) if (n == button) return;
        fail("버튼 위를 다른 노드가 가린다: " + hit);
    }

    /** JavaFX 마우스 선택 규칙대로 장면 좌표에서 맨 위(나중에 그려진) 노드를 찾는다. */
    private static Node topmost(Node node, double x, double y) {
        if (!node.isVisible() || node.isMouseTransparent()) return null;
        if (node instanceof Parent parent) {
            var kids = parent.getChildrenUnmodifiable();
            for (int i = kids.size() - 1; i >= 0; i--) {
                Node hit = topmost(kids.get(i), x, y);
                if (hit != null) return hit;
            }
            if (!node.isPickOnBounds()) return null;
        }
        return node.contains(node.sceneToLocal(x, y)) ? node : null;
    }

    private static Button button(Parent root, String id) {
        return (Button) root.lookup("#" + id);
    }

    private static void topOut(P2pMatch match) {
        for (int i = 0; i < 200 && match.outcome().isEmpty() && !match.waitingForResult(); i++) {
            match.handle(GameCommand.HARD_DROP);
        }
    }

    @Test
    void launcherShowsBothBoardsAndKeysMoveMyPiece() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.ITEM, Difficulty.NORMAL);
                Scene scene = new Scene(new StackPane(), 960, 640);
                stage.setScene(scene);
                stage.show();
                P2pMatch peer = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                peer.install();
                new P2pGameScreenLauncher(scene::setRoot, settings(), mode -> { })
                        .start(link.server(), P2pRole.SERVER, config, new P2pGameLauncher.Exit() {
                            @Override public void returnToLobby() { }
                            @Override public void returnToP2pStart() { }
                        });
                P2pGameView view = assertInstanceOf(P2pGameView.class, scene.getRoot());
                view.applyCss();
                view.layout();
                view.redraw();
                assertTrue(labels(view).contains("나 (서버)"));
                assertTrue(labels(view).contains("상대 (클라이언트)"));
                assertFalse(labels(view).contains("상대 화면을 기다리는 중"), "상대 첫 보드를 바로 받음");

                view.requestFocus();
                int before = peerViewOfMyColumn(peer);
                press(scene, KeyCode.LEFT);
                view.advanceFrame(P2pMatch.BOARD_SEND_INTERVAL_MS);
                assertEquals(before - 1, peerViewOfMyColumn(peer), "←로 내 블록 이동, 상대 화면에도 반영");
                capture(scene, "playing");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void customKeysStillWorkWithoutTheControlsGuide() throws Exception {
        onFx(() -> {
            LinkedFakeChannels link = new LinkedFakeChannels();
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            P2pMatch match = new P2pMatch(link.server(), P2pRole.SERVER, config, P2pMatch.engineFor(config));
            match.install();
            var map = new java.util.EnumMap<>(GameKeyBindings.defaults().asMap());
            map.put(GameCommand.HARD_DROP, KeyCode.F);
            map.put(GameCommand.HOLD, KeyCode.R);
            P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), new GameKeyBindings(map), () -> { }, () -> { });
            new Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            assertNull(view.lookup(".p2p-controls"));
            press(view.getScene(), KeyCode.R);
            assertNotNull(match.mySnapshot().holdBlock());
            int landed = match.myLandingCount();
            press(view.getScene(), KeyCode.F);
            assertEquals(landed + 1, match.myLandingCount());
        });
    }

    @Test
    void myBoardShowsTheTSpinBackToBackAndComboBanner() throws Exception {
        onFx(() -> {
            LinkedFakeChannels link = new LinkedFakeChannels();
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            com.team10.tetris.game.GameEngine engine = P2pMatch.engineFor(config);
            P2pMatch match = new P2pMatch(link.server(), P2pRole.SERVER, config, engine);
            match.install();
            P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
            Scene scene = new Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            view.redraw();
            Label banner = (Label) view.lookup(".clear-banner");
            assertEquals(0, banner.getOpacity(), "처음에는 보이지 않는다");
            for (int round = 0; round < 2; round++) {
                for (int row = 16; row < com.team10.tetris.game.Board.HEIGHT; row++)
                    for (int col = 0; col < com.team10.tetris.game.Board.WIDTH - 1; col++) engine.getBoard().setCell(row, col, 1);
                engine.setCurrentBlock(new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.I, 12, 9));
                engine.rotateClockwise();
                engine.hardDrop();
                engine.advanceClear(com.team10.tetris.game.GameEngine.LINE_CLEAR_DURATION_MS);
            }
            view.redraw();
            assertEquals("TETRIS\nBACK-TO-BACK\n1 COMBO", banner.getText());
            assertEquals(1, banner.getOpacity(), 0.001);
            capture(scene, "clear-banner");
        });
    }

    @Test
    void plainLandingShakesAndOneLineClearGlowsMyBoard() throws Exception {
        onFx(() -> {
            LinkedFakeChannels link = new LinkedFakeChannels();
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            com.team10.tetris.game.GameEngine engine = P2pMatch.engineFor(config);
            P2pMatch match = new P2pMatch(link.server(), P2pRole.SERVER, config, engine);
            match.install();
            P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
            view.setEffectVolume(() -> 0);
            new Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            javafx.scene.canvas.Canvas mine = view.lookupAll("*").stream()
                    .filter(n -> n instanceof javafx.scene.canvas.Canvas c && c.getWidth() == 280).map(n -> (javafx.scene.canvas.Canvas) n)
                    .findFirst().orElseThrow();
            view.redraw();
            engine.setCurrentBlock(new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.O, 0, 0));
            engine.hardDrop(); // 줄 삭제 없는 착지
            boolean shook = false;
            for (int i = 0; i < 20; i++) { view.advanceFrame(10); shook |= mine.getTranslateY() != 0; }
            assertTrue(shook, "블록이 내려앉기만 해도 내 보드가 흔들린다");
            assertNull(mine.getEffect(), "줄을 안 지웠으면 빛나지 않는다");

            int bottom = com.team10.tetris.game.Board.HEIGHT - 1;
            for (int row = 0; row <= bottom; row++)
                for (int col = 0; col < com.team10.tetris.game.Board.WIDTH; col++)
                    engine.getBoard().setCell(row, col, row == bottom && col > 0 ? 1 : 0); // 맨 아랫줄 0열만 빈칸
            engine.setCurrentBlock(new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.I, 0, 0));
            engine.rotateClockwise();
            int before = engine.getTotalClearedLines();
            engine.hardDrop();
            engine.advanceClear(com.team10.tetris.game.GameEngine.LINE_CLEAR_DURATION_MS);
            view.redraw();
            assertTrue(engine.getTotalClearedLines() > before, "테스트 준비: 줄이 지워져야 한다");
            assertInstanceOf(javafx.scene.effect.Glow.class, mine.getEffect(), "한 줄만 지워도 빛난다");
        });
    }

    @Test
    void clearingFourLinesShakesAndGlowsMyBoard() throws Exception {
        onFx(() -> {
            LinkedFakeChannels link = new LinkedFakeChannels();
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            com.team10.tetris.game.GameEngine engine = P2pMatch.engineFor(config);
            P2pMatch match = new P2pMatch(link.server(), P2pRole.SERVER, config, engine);
            match.install();
            P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
            view.setEffectVolume(() -> 0);
            view.setCharacterSkin(com.team10.tetris.shop.SkinCatalog.find("annie").orElseThrow());
            new Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            javafx.scene.canvas.Canvas mine = view.lookupAll("*").stream()
                    .filter(n -> n instanceof javafx.scene.canvas.Canvas c && c.getWidth() == 280).map(n -> (javafx.scene.canvas.Canvas) n)
                    .findFirst().orElseThrow();
            view.redraw();
            assertEquals(0, mine.getTranslateY());
            for (int row = 16; row < com.team10.tetris.game.Board.HEIGHT; row++)
                for (int col = 1; col < com.team10.tetris.game.Board.WIDTH; col++) engine.getBoard().setCell(row, col, 1);
            engine.setCurrentBlock(new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.I, 12, 0));
            engine.rotateClockwise();
            engine.hardDrop();
            boolean shook = false;
            for (int i = 0; i < 20; i++) { view.advanceFrame(10); shook |= mine.getTranslateY() != 0; }
            assertTrue(shook, "4줄 삭제 블록이 내려앉으면 내 보드가 흔들린다");
            engine.advanceClear(com.team10.tetris.game.GameEngine.LINE_CLEAR_DURATION_MS);
            view.redraw();
            assertInstanceOf(javafx.scene.effect.Glow.class, mine.getEffect(), "4줄이 사라지면 빛난다");
            var character = (com.team10.tetris.ui.CharacterCutIn) view.lookup("#four-line-character");
            assertTrue(character.isVisible());
            assertTrue(character.getImage().getUrl().endsWith("annie.png"));
            var clip = (javafx.scene.shape.Rectangle)character.getParent().getClip();
            assertNotNull(clip, "대전 캐릭터도 시안 영역 밖으로 나오지 않는다");
            assertEquals(960, clip.getWidth());
            assertEquals(640, clip.getHeight());
            character.advance(350);
            view.redraw();
            assertEquals(0, character.getTranslateX(), 1e-9, "같은 기록을 다시 그려도 재발동하지 않는다");
            view.getScene().setRoot(new javafx.scene.layout.Pane());
            assertFalse(character.isVisible(), "대기실로 나가면 연출을 종료한다");
        });
    }

    @Test
    void opponentFourLineClearShakesAndGlowsOnlyTheirBoard() throws Exception {
        onFx(() -> {
            LinkedFakeChannels link = new LinkedFakeChannels();
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            com.team10.tetris.game.GameEngine mineEngine = P2pMatch.engineFor(config);
            P2pMatch match = new P2pMatch(link.server(), P2pRole.SERVER, config, mineEngine);
            match.install();
            com.team10.tetris.game.GameEngine theirEngine = P2pMatch.engineFor(config);
            P2pMatch peer = new P2pMatch(link.client(), P2pRole.CLIENT, config, theirEngine);
            peer.install();
            P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
            view.setCharacterSkin(com.team10.tetris.shop.SkinCatalog.find("levi").orElseThrow());
            view.setEffectVolume(() -> 0);
            new Scene(view, 960, 640);
            view.applyCss();
            view.layout();
            javafx.scene.canvas.Canvas mine = view.lookupAll("*").stream()
                    .filter(n -> n instanceof javafx.scene.canvas.Canvas c && c.getWidth() == 280).map(n -> (javafx.scene.canvas.Canvas) n)
                    .findFirst().orElseThrow();
            javafx.scene.canvas.Canvas theirs = view.lookupAll("*").stream()
                    .filter(n -> n instanceof javafx.scene.canvas.Canvas c && c.getWidth() == 168 && c.getHeight() == 336)
                    .map(n -> (javafx.scene.canvas.Canvas) n).findFirst().orElseThrow();
            view.redraw();
            assertEquals(0, theirs.getTranslateY());
            for (int row = 16; row < com.team10.tetris.game.Board.HEIGHT; row++)
                for (int col = 1; col < com.team10.tetris.game.Board.WIDTH; col++) theirEngine.getBoard().setCell(row, col, 1);
            theirEngine.setCurrentBlock(new com.team10.tetris.game.Tetromino(com.team10.tetris.game.TetrominoType.I, 12, 0));
            theirEngine.rotateClockwise();
            theirEngine.hardDrop();
            peer.advance(P2pMatch.BOARD_SEND_INTERVAL_MS);
            boolean shook = false;
            for (int i = 0; i < 20; i++) { view.advanceFrame(10); shook |= theirs.getTranslateY() != 0; }
            assertTrue(shook, "상대가 4줄을 지우면 상대 보드가 흔들린다");
            assertEquals(0, mine.getTranslateY(), "내 보드는 그대로");
            theirEngine.advanceClear(com.team10.tetris.game.GameEngine.LINE_CLEAR_DURATION_MS);
            peer.advance(P2pMatch.BOARD_SEND_INTERVAL_MS);
            view.redraw();
            assertInstanceOf(javafx.scene.effect.Glow.class, theirs.getEffect(), "상대 4줄이 사라지면 상대 보드가 빛난다");
            assertNull(mine.getEffect());
            assertFalse(view.lookup("#four-line-character").isVisible(), "상대 4줄에는 내 캐릭터가 나오지 않는다");
        });
    }

    @Test
    void clipPlaysBeforeTheResultForALoss() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                int[] played = {0};
                Runnable[] pending = {null};
                com.team10.tetris.ui.FinishClip clip = new com.team10.tetris.ui.FinishClip() {
                    final javafx.scene.layout.StackPane view = new javafx.scene.layout.StackPane();
                    public javafx.scene.layout.Region view() { return view; }
                    public void play(Runnable done) { played[0]++; pending[0] = done; }
                    public boolean playing() { return pending[0] != null; }
                    public void skip() { Runnable d = pending[0]; pending[0] = null; if (d != null) d.run(); }
                };
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
                view.setFinishClip(clip);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();

                topOut(client);
                server.advance(P2pMatch.TOP_OUT_GRACE_MS);
                view.redraw();
                assertEquals(1, played[0], "패배하면 결과 창 전에 영상");
                assertFalse(labels(view).contains("패배"), "영상이 끝나기 전에는 결과 창이 없다");
                clip.skip();
                assertTrue(labels(view).contains("패배"), "건너뛰면 결과 창");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void noClipPlaysWhenTheConnectionDrops() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                new P2pMatch(link.server(), P2pRole.SERVER, config).install();
                client.install();
                int[] played = {0};
                com.team10.tetris.ui.FinishClip clip = new com.team10.tetris.ui.FinishClip() {
                    final javafx.scene.layout.StackPane view = new javafx.scene.layout.StackPane();
                    public javafx.scene.layout.Region view() { return view; }
                    public void play(Runnable done) { played[0]++; }
                    public boolean playing() { return false; }
                    public void skip() { }
                };
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
                view.setFinishClip(clip);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                link.client().close();
                view.redraw();
                assertEquals(0, played[0], "연결이 끊겨도 영상은 재생하지 않는다");
                assertTrue(labels(view).contains("상대와의 연결이 끊겼습니다."));
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void outcomeIsReportedExactlyOnceForAchievements() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                java.util.List<P2pMatch.Outcome> reported = new java.util.ArrayList<>();
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
                view.setFinishClip(null);
                view.setOnOutcome(reported::add);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                view.redraw();
                assertTrue(reported.isEmpty(), "진행 중에는 전달하지 않는다");
                topOut(client);
                server.advance(P2pMatch.TOP_OUT_GRACE_MS);
                view.redraw();
                view.redraw();
                assertEquals(java.util.List.of(P2pMatch.Outcome.LOSE), reported, "승패가 정해지면 한 번만 전달한다");
            } finally {
                stage.close();
            }
        });
    }

    private static int peerViewOfMyColumn(P2pMatch peer) {
        return peer.opponentSnapshot().orElseThrow().currentBlock().col();
    }

    @Test
    void resultShowsAndButtonReturnsToLobbyOrStart() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                AtomicInteger lobby = new AtomicInteger();
                AtomicInteger start = new AtomicInteger();
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), settings(), mode -> { },
                        lobby::incrementAndGet, start::incrementAndGet);
                view.setFinishClip(null);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();

                topOut(client);
                view.redraw();
                assertTrue(labels(view).stream().anyMatch(text -> text.endsWith("결과 확인 중…")));
                server.advance(P2pMatch.TOP_OUT_GRACE_MS);
                view.redraw();
                assertTrue(labels(view).contains("패배"));
                Button button = (Button) view.lookupAll(".button").stream()
                        .filter(node -> ((Button) node).getText().replaceFirst("^▶ ", "").equals("대기실로")).findFirst().orElseThrow();
                assertTrue(button.isVisible());
                capture(scene, "result");

                view.requestFocus();
                press(scene, KeyCode.ENTER);
                assertEquals(1, lobby.get(), "Enter로 대기실");

                // 결과 창의 [처음 화면으로]도 눌러 볼 수 있다.
                Button startButton = (Button) view.lookupAll(".button").stream()
                        .filter(node -> ((Button) node).getText().equals("P2P 나가기")).findFirst().orElseThrow();
                startButton.fire();
                assertEquals(1, start.get());
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void eachDisplayModeKeepsBoardsAndSettingsAccessibleByMouseAndKeyboard() throws Exception {
        onFx(() -> {
            for (var mode : com.team10.tetris.settings.DisplayMode.values()) {
                for (var rule : VersusRule.values()) {
                    var settings = settings();
                    settings.setDisplayMode(mode);
                    var link = new LinkedFakeChannels();
                    var config = VersusConfig.of(rule, Difficulty.NORMAL);
                    var match = new P2pMatch(link.server(), P2pRole.SERVER, config);
                    match.install();
                    var chat = new com.team10.tetris.chat.ChatSession(link.server());
                    var view = new P2pGameView(match, new CanvasBoardRenderer(true), settings, ignored -> {}, () -> {}, () -> {}, chat);
                    int width = mode == com.team10.tetris.settings.DisplayMode.PORTRAIT ? 640
                            : mode == com.team10.tetris.settings.DisplayMode.FULL_SCREEN ? 1920 : 960;
                    int height = mode == com.team10.tetris.settings.DisplayMode.PORTRAIT ? 900 : width == 1920 ? 1080 : 640;
                    var scene = new Scene(view, width, height);
                    view.applyCss(); view.layout(); view.layout();
                    var next = view.lookup(".battle-next-card");
                    var hold = view.lookup(".battle-hold-card");
                    var attack = view.lookup(".battle-attack-card");
                    var nextBounds = next.localToScene(next.getLayoutBounds());
                    var holdBounds = hold.localToScene(hold.getLayoutBounds());
                    var attackBounds = attack.localToScene(attack.getLayoutBounds());
                    double scale = height / (mode == com.team10.tetris.settings.DisplayMode.PORTRAIT ? 900.0 : 640.0);
                    assertEquals(8 * scale, holdBounds.getMinY() - nextBounds.getMaxY(), .5);
                    assertEquals(8 * scale, attackBounds.getMinY() - holdBounds.getMaxY(), .5);
                    if (mode == com.team10.tetris.settings.DisplayMode.PORTRAIT) {
                        Node chatPanel = view.lookup(".chat-panel");
                        assertFalse(chatPanel.isVisible());
                        ((Button) view.lookup("#battle-p2p-chat")).fire();
                        assertTrue(chatPanel.isVisible());
                        press(scene, KeyCode.ESCAPE);
                        assertFalse(chatPanel.isVisible());
                    }
                    var boards = view.lookupAll("Canvas").stream().filter(n -> ((javafx.scene.canvas.Canvas) n).getHeight() > 250)
                            .map(javafx.scene.canvas.Canvas.class::cast).toList();
                    assertEquals(2, boards.size(), mode.toString());
                    for (var board : boards) {
                        var bounds = board.localToScene(board.getBoundsInLocal());
                        assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= width + 1
                                && bounds.getMinY() >= 0 && bounds.getMaxY() <= height + 1, bounds.toString());
                    }
                    var mine = boards.stream().filter(b -> b.getWidth() > 250).findFirst().orElseThrow();
                    int before = match.mySnapshot().currentBlock().col();
                    mine.getOnMouseClicked().handle(new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED,
                            1, 1, 1, 1, javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false,
                            false, false, false, false, false, true, null));
                    assertEquals(before - 1, match.mySnapshot().currentBlock().col());
                    ((Button) view.lookup("#battle-p2p-settings")).fire();
                    assertTrue(view.menuOpen());
                    press(scene, KeyCode.ESCAPE);
                    assertFalse(view.menuOpen());
                    press(scene, KeyCode.ESCAPE);
                    assertTrue(view.menuOpen());
                    view.applyCss(); view.layout(); view.layout();
                    ((Button) view.lookup("#p2p-resume")).fire();
                    assertFalse(view.menuOpen());
                    press(scene, KeyCode.C);
                    assertNotNull(match.mySnapshot().holdBlock());
                    if (rule == VersusRule.ITEM) capture(scene, "final-v2-" + mode.name().toLowerCase());
                    scene.setRoot(new javafx.scene.layout.Pane());
                }
            }
        });
    }

    @Test
    void portraitResultKeepsBothBoardsBehindTheCenteredCard() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), GameKeyBindings.defaults(),
                        () -> { }, () -> { });
                view.setFinishClip(null);
                Scene scene = new Scene(view, 640, 900);
                stage.setScene(scene);
                stage.show();
                topOut(client);
                server.advance(P2pMatch.TOP_OUT_GRACE_MS);
                view.redraw();
                view.applyCss(); view.layout(); view.applyCss(); view.layout();
                Node title = view.lookupAll(".p2p-result-title").stream().findFirst().orElseThrow();
                var panel = d(view, title.getParent().localToScene(title.getParent().getLayoutBounds()));
                assertEquals(40, panel.getMinX(), 2, "V4-P 결과 창 x: " + panel);
                assertEquals(285, panel.getMinY(), 2, "V4-P 결과 창 y: " + panel);
                assertEquals(2, view.lookupAll(".battle-board-frame").stream().filter(Node::isVisible).count());
                capture(scene, "result-portrait");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void disconnectDuringGameShowsMessage() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.HARD);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                server.install();
                P2pGameView view = new P2pGameView(server, new CanvasBoardRenderer(), settings(), mode -> { },
                        () -> { }, () -> { });
                view.setFinishClip(null);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                view.redraw();
                assertTrue(labels(view).contains("상대 화면을 기다리는 중"));
                assertTrue(labels(view).stream().anyMatch(text -> text.equals("02:00")));

                link.client().close();
                view.redraw();
                assertTrue(labels(view).contains("상대와의 연결이 끊겼습니다."));
                capture(scene, "disconnected");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void boardsFitAtEveryWindowSize() throws Exception {
        onFx(() -> {
            for (int[] size : new int[][] {{960, 640}, {1920, 1080}, {640, 480}}) {
                Stage stage = new Stage();
                try {
                    LinkedFakeChannels link = new LinkedFakeChannels();
                    VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                    P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                    P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                    server.install();
                    client.install();
                    P2pGameView view = new P2pGameView(server, new CanvasBoardRenderer(), settings(), mode -> { },
                            () -> { }, () -> { });
                    view.setFinishClip(null);
                    Scene scene = new Scene(view, size[0], size[1]);
                    stage.setScene(scene);
                    stage.show();
                    view.applyCss();
                    view.layout();
                    view.redraw();
                    String name = size[0] + "x" + size[1];
                    for (Node canvas : view.lookupAll(".canvas")) {
                        var b = canvas.localToScene(canvas.getBoundsInLocal());
                        assertTrue(b.getMaxX() <= size[0] + 1, name + " 가로 범위");
                    }
                    capture(scene, name);
                } finally {
                    stage.close();
                }
            }
        });
    }

    // ---- ESC 설정 창과 기권 ----

    @Test
    void escOpensLimitedSettingsWhileGameKeepsRunning() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                GameSettings settings = settings();
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), settings, mode -> { },
                        () -> { }, () -> { });
                view.setScreenShake(settings::isScreenShake);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                view.requestFocus();

                press(scene, KeyCode.ESCAPE);
                assertTrue(view.menuOpen(), "ESC로 설정 창");
                view.applyCss();
                view.layout();
                List<String> texts = labels(view);
                assertTrue(texts.contains("화면 모드") && texts.contains("조작 키") && texts.contains("색맹 모드"));
                for (String removed : List.of("기본 낙하 속도", "데모 모드", "데모 아이템 지급 간격", "스코어보드")) {
                    assertFalse(texts.contains(removed), removed + "은 P2P 설정 창에 없음");
                }
                assertTrue(texts.contains("화면 흔들림"));
                var shakeToggles = view.lookupAll(".toggle-button").stream()
                        .filter(javafx.scene.control.ToggleButton.class::isInstance)
                        .map(javafx.scene.control.ToggleButton.class::cast)
                        .filter(toggle -> toggle.getAccessibleText() != null
                                && toggle.getAccessibleText().startsWith("화면 흔들림 "))
                        .toList();
                assertEquals(2, shakeToggles.size());
                for (String choice : List.of("OFF", "ON", "OFF")) {
                    shakeToggles.stream().filter(toggle -> toggle.getText().equals(choice))
                            .findFirst().orElseThrow().fire();
                    assertEquals(choice.equals("ON"), settings.isScreenShake());
                }
                assertNotNull(button(view, "save-settings"));
                assertNull(button(view, "reset-settings"), "설정 초기화 없음");
                capture(scene, "settings");

                // 창이 열려 있어도 내 블록은 떨어지고 상대 화면에도 보인다. 방향키는 블록을 움직이지 않는다.
                int row = client.mySnapshot().currentBlock().row();
                int col = client.mySnapshot().currentBlock().col();
                press(scene, KeyCode.LEFT);
                view.advanceFrame(3000);
                assertTrue(client.mySnapshot().currentBlock().row() > row, "게임은 계속 진행");
                assertEquals(col, client.mySnapshot().currentBlock().col(), "창이 열려 있으면 조작 없음");
                assertEquals(client.mySnapshot().currentBlock().row(),
                        server.opponentSnapshot().orElseThrow().currentBlock().row(), "상대 화면도 진행");

                // 창에서 키를 바꾸면 닫은 뒤 바로 그 키로 조작한다.
                settings.setKeyBindings(new GameKeyBindings(java.util.Map.of(
                        GameCommand.LEFT, KeyCode.A, GameCommand.RIGHT, KeyCode.D,
                        GameCommand.ROTATE, KeyCode.W, GameCommand.DOWN, KeyCode.S,
                        GameCommand.HARD_DROP, KeyCode.SPACE, GameCommand.HOLD, KeyCode.C))); // demo-main은 6개 키
                button(view, "save-settings").fire();
                press(scene, KeyCode.ESCAPE);
                assertFalse(view.menuOpen(), "ESC로 닫기");
                assertFalse(settings.isScreenShake(), "저장한 화면 흔들림 설정 유지");
                int before = client.mySnapshot().currentBlock().col();
                press(scene, KeyCode.A);
                assertEquals(before - 1, client.mySnapshot().currentBlock().col(), "바꾼 키 적용");
                assertNull(view.lookup(".p2p-controls"));
                var board = view.lookupAll("*").stream()
                        .filter(node -> node instanceof javafx.scene.canvas.Canvas canvas
                                && canvas.getWidth() == 280 && canvas.getHeight() == 560)
                        .findFirst().orElseThrow();
                int landings = client.myLandingCount();
                client.handle(GameCommand.HARD_DROP);
                assertEquals(landings + 1, client.myLandingCount(), "무삭제 착지가 발생해야 함");
                for (int frame = 0; frame < 20; frame++) {
                    view.advanceFrame(10);
                    assertEquals(0.0, board.getTranslateY(), "OFF 상태에서는 착지 후에도 흔들리지 않음");
                }

            } finally {
                stage.close();
            }
        });
    }

    @Test
    void forfeitLeavesToLobbyAtOnceAndOpponentSeesWin() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            Stage peerStage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                AtomicInteger lobby = new AtomicInteger();
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), settings(), mode -> { },
                        lobby::incrementAndGet, () -> { });
                P2pGameView peerView = new P2pGameView(server, new CanvasBoardRenderer(), settings(), mode -> { },
                        () -> { }, () -> { });
                view.setFinishClip(null); // demo-main: 결과 전 마무리 영상 없이 바로 결과 창(기권한 쪽도 결과 창을 본다)
                peerView.setFinishClip(null);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                Scene peerScene = new Scene(peerView, 960, 640);
                peerStage.setScene(peerScene);
                peerStage.show();
                view.requestFocus();

                press(scene, KeyCode.ESCAPE);
                view.applyCss(); // ScrollPane 안의 버튼은 스킨이 생긴 뒤 찾을 수 있다
                view.layout();
                // 키보드만으로: [기권하기] → 확인창(초점 [아니요]) → Enter는 취소, → 후 Enter는 기권.
                button(view, "p2p-forfeit").requestFocus();
                press(scene, KeyCode.ENTER);
                assertTrue(labels(view).contains("기권하겠습니까?"));
                assertSame(button(view, "p2p-forfeit-no"), scene.getFocusOwner(), "처음 초점은 [아니요]");
                press(scene, KeyCode.DOWN); // 뒤쪽 설정 목록으로 초점이 빠지지 않는다
                assertSame(button(view, "p2p-forfeit-yes"), scene.getFocusOwner());
                press(scene, KeyCode.UP);
                press(scene, KeyCode.ENTER);
                assertFalse(labels(view).contains("기권하겠습니까?"), "[아니요]는 설정 창으로 돌아간다");
                assertTrue(client.result().isEmpty(), "아니요를 누르면 기권하지 않는다");
                assertSame(button(view, "p2p-forfeit"), scene.getFocusOwner(), "닫으면 [기권하기]로 초점 복귀");
                press(scene, KeyCode.ENTER);
                press(scene, KeyCode.ESCAPE);
                assertFalse(labels(view).contains("기권하겠습니까?"), "ESC도 취소");
                assertTrue(client.result().isEmpty());
                assertTrue(view.menuOpen(), "ESC는 확인창만 닫고 설정 창은 그대로");
                assertSame(button(view, "p2p-forfeit"), scene.getFocusOwner());
                press(scene, KeyCode.ENTER);
                assertTrue(labels(view).contains("기권하겠습니까?"), "Enter로 다시 열린다");
                press(scene, KeyCode.RIGHT);
                assertSame(button(view, "p2p-forfeit-yes"), scene.getFocusOwner(), "→로 [예]");
                press(scene, KeyCode.ENTER);
                assertEquals(0, lobby.get(), "[예]를 눌러도 바로 나가지 않고 결과 화면을 본다");
                assertTrue(labels(view).contains("기권했습니다."));
                view.applyCss();
                view.layout();
                assertClickable(lobbyButton(view)); // 빈 설정 창 층이 결과 버튼 클릭을 가리던 문제
                press(scene, KeyCode.ENTER);
                assertEquals(1, lobby.get(), "결과 화면의 [대기실로]로 나간다");
                assertEquals(P2pMatch.Outcome.LOSE, client.outcome().orElseThrow());
                assertEquals(P2pMatch.Outcome.WIN, server.outcome().orElseThrow());
                assertEquals(VersusResult.Reason.FORFEIT, server.result().orElseThrow().reason());
                peerView.redraw();
                assertTrue(labels(peerView).contains("승리!"));
                assertTrue(labels(peerView).contains("상대가 기권했습니다."));
                peerView.applyCss();
                peerView.layout();
                assertClickable(lobbyButton(peerView));
                capture(peerScene, "opponent-forfeit");
            } finally {
                stage.close();
                peerStage.close();
            }
        });
    }

    @Test
    void resultArrivingWhileSettingsOpenClosesWindowAndShowsResult() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                AtomicInteger lobby = new AtomicInteger();
                P2pGameView view = new P2pGameView(client, new CanvasBoardRenderer(), settings(), mode -> { },
                        lobby::incrementAndGet, () -> { });
                view.setFinishClip(null); // demo-main: 결과 전 마무리 영상 없이 바로 결과 창
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                view.requestFocus();
                press(scene, KeyCode.ESCAPE);
                assertTrue(view.menuOpen());

                server.forfeit();
                assertFalse(view.menuOpen(), "결과가 오면 설정 창을 닫음");
                assertTrue(labels(view).contains("승리!"));
                assertTrue(labels(view).contains("상대가 기권했습니다."));
                assertEquals(0, lobby.get(), "이긴 쪽은 결과 화면에서 직접 돌아감");
                press(scene, KeyCode.ENTER);
                assertEquals(1, lobby.get());
            } finally {
                stage.close();
            }
        });
    }
}
