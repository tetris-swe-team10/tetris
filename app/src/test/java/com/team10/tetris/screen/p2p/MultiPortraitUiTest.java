package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.multi.MultiProtocol.AttackRouted;
import com.team10.tetris.multi.MultiProtocol.IncomingAttack;
import com.team10.tetris.multi.MultiProtocol.MatchEnd;
import com.team10.tetris.multi.MultiProtocol.PlayerBoard;
import com.team10.tetris.multi.MultiProtocol.PlayerOut;
import com.team10.tetris.multi.MultiProtocol.Standing;
import com.team10.tetris.multi.MultiConnector;
import com.team10.tetris.multi.MultiGameView;
import com.team10.tetris.multi.MultiMatch;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.RoomChatFeed;
import com.team10.tetris.multi.RoomChatSession;
import com.team10.tetris.ui.CanvasBoardRenderer;
import com.team10.tetris.multi.MultiLobbyFlow;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.Roster;
import com.team10.tetris.multi.MultiServer;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.FakeConnectionChannel;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.layout.Pane;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/** 다인 대전 세로 시안(I-P21 접속 · I-P22 대기실, 640×900). 캡처는 build/ui-smoke/multi-portrait-*.png */
@Tag("ui")
class MultiPortraitUiTest {

    /** 장면 좌표를 640×900 시안 좌표로 바꾼다. Stage가 화면 높이에 맞춰 시안을 줄이고 가운데 놓아도 같은 값이 나온다. */
    static javafx.geometry.Bounds d(Node view, javafx.geometry.Bounds b) {
        var root = (javafx.scene.layout.Region) view.getScene().getRoot();
        double s = Math.min(root.getWidth() / 640, root.getHeight() / 900);
        double ox = (root.getWidth() - 640 * s) / 2, oy = (root.getHeight() - 900 * s) / 2;
        return new javafx.geometry.BoundingBox((b.getMinX() - ox) / s, (b.getMinY() - oy) / s, b.getWidth() / s, b.getHeight() / s);
    }
    private interface Body { void run() throws Exception; }

    private static void onFx(Body body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable t) { failure.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    static void settle(Scene scene) {
        for (int i = 0; i < 3; i++) { scene.getRoot().applyCss(); scene.getRoot().layout(); }
    }

    static void capture(Scene scene, String name) throws IOException {
        var image = scene.snapshot(null);
        BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++)
            for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/multi-portrait-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    private static final MultiConnector NO_NETWORK = new MultiConnector() {
        @Override public MultiServer openServer() throws IOException { throw new IOException("테스트"); }
        @Override public ConnectionChannel connect(String host, int port) { return new FakeConnectionChannel(); }
        @Override public int port() { return 52011; }
    };

    /** 화면 안(640×900)에 보이는 글자·버튼·입력칸이 모두 들어가는지. */
    private static void assertInside(Scene scene, Node root, String what) {
        for (Node node : root.lookupAll(".button")) check(scene, node, what);
        for (Node node : root.lookupAll(".label")) {
            if (node.isVisible() && node.getParent() != null && ((Label) node).getText() != null && !((Label) node).getText().isBlank()) {
                check(scene, node, what);
            }
        }
    }

    private static void check(Scene scene, Node node, String what) {
        for (Node x = node; x != null; x = x.getParent()) if (!x.isVisible()) return;
        var b = d(node, node.localToScene(node.getBoundsInLocal()));
        assertTrue(b.getMinX() >= -1 && b.getMaxX() <= 641 && b.getMinY() >= -1 && b.getMaxY() <= 901,
                what + ": 화면 밖 " + node + " " + b);
    }

    @Test
    void connectScreenStacksTheCardsInAPortraitWindow() throws Exception {
        onFx(() -> {
            MultiConnectFlow flow = new MultiConnectFlow(NO_NETWORK, null);
            MultiConnectScreen view = new MultiConnectScreen(flow, () -> { });
            Stage stage = new Stage();
            Scene scene = new Scene(view, 640, 900);
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                var buttons = view.lookupAll(".button").stream().filter(n -> n instanceof javafx.scene.control.Button b
                        && ("방 만들기".equals(b.getText()) || "방 들어가기".equals(b.getText()))).toList();
                assertEquals(2, buttons.size());
                var host = d(view, buttons.get(0).localToScene(buttons.get(0).getBoundsInLocal()));
                var guest = d(view, buttons.get(1).localToScene(buttons.get(1).getBoundsInLocal()));
                assertTrue(guest.getMinY() >= host.getMaxY(), "방 만들기 카드 아래에 방 들어가기 카드: " + host + " / " + guest);
                assertTrue(host.getWidth() > 500, "카드가 화면 너비를 쓴다: " + host);
                assertInside(scene, view, "connect");
                capture(scene, "connect");

                flow.chooseJoin("손님");
                settle(scene);
                assertInside(scene, view, "join");
                capture(scene, "join");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void lobbyListsPlayersAboveTheSettingsAndChat() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            MultiLobbyFlow flow = new MultiLobbyFlow(channel, 1, null, (c, id, start, exit) -> { });
            MultiLobbyScreen view = new MultiLobbyScreen(flow);
            flow.start();
            channel.receiveFromPeer(new Roster(List.of(new PlayerInfo(1, "SEOUL", true, false, true),
                    new PlayerInfo(2, "MINJI", false, true, true), new PlayerInfo(3, "HAN", false, false, true)),
                    VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), false));
            Stage stage = new Stage();
            Scene scene = new Scene(view, 640, 900);
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                Node chat = view.lookup(".chat-panel");
                assertNotNull(chat, "세로 대기실에도 채팅이 있다");
                var chatBounds = d(view, chat.localToScene(chat.getLayoutBounds()));
                assertEquals(24, chatBounds.getMinX(), 2);
                assertTrue(chatBounds.getMaxY() <= 900 && chatBounds.getWidth() > 560, "채팅 띠: " + chatBounds);
                var rows = view.lookupAll(".p2p-player-row").stream().toList();
                assertEquals(4, rows.size(), "참가자 칸 4개(빈 자리 포함)");
                var first = d(view, rows.get(0).localToScene(rows.get(0).getBoundsInLocal()));
                assertTrue(first.getWidth() > 500, "참가자 줄은 화면 너비: " + first);
                Region settings = (Region) view.lookupAll(".p2p-card").stream().reduce((a, b) -> b).orElseThrow();
                var settingsBounds = d(view, settings.localToScene(settings.getLayoutBounds()));
                assertTrue(settingsBounds.getMaxY() <= chatBounds.getMinY(), "설정 판은 채팅 위: " + settingsBounds);
                assertInside(scene, view, "lobby");
                capture(scene, "lobby");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void gameShowsMyBoardOnTheLeftAndTheOpponentsInTheRightColumn() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            RoomChatSession session = new RoomChatSession(channel);
            session.enterRoom("p2p", 1);
            List<PlayerInfo> players = List.of(new PlayerInfo(1, "SEOUL", true, false, false),
                    new PlayerInfo(2, "MINJI", false, false, false), new PlayerInfo(3, "HAN", false, false, false),
                    new PlayerInfo(4, "DOHA", false, false, false));
            MultiMatch match = new MultiMatch(session, 1, new MatchStart(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), players));
            match.install();
            MultiGameView view = new MultiGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(),
                    () -> { }, () -> { }, new RoomChatFeed(session));
            Stage stage = new Stage();
            Scene scene = new Scene(view, 640, 900);
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                var canvases = view.lookupAll("Canvas").stream().map(n -> (javafx.scene.canvas.Canvas) n).toList();
                var mine = canvases.stream().filter(c -> c.getHeight() == 480).findFirst().orElseThrow();
                var m = d(view, mine.localToScene(mine.getBoundsInLocal()));
                assertEquals(28, m.getMinX(), 2, "I-P23 내 보드 x: " + m);
                assertEquals(156, m.getMinY(), 2);
                assertEquals(284, m.getWidth(), 3);
                var small = canvases.stream().filter(c -> c.getHeight() == 184).toList();
                assertEquals(3, small.size(), "상대 보드 3개");
                double previousMax = 340;
                for (var c : small) {
                    var b = d(view, c.localToScene(c.getBoundsInLocal()));
                    assertTrue(b.getMinX() >= previousMax - 1 && b.getMaxX() <= 640 && b.getMinY() >= 360 && b.getMaxY() <= 560,
                            "상대 보드가 오른쪽 열에 겹치지 않고 있다: " + b);
                    previousMax = b.getMaxX();
                }
                var chatBounds = d(view, view.lookup(".chat-panel").localToScene(view.lookup(".chat-panel").getLayoutBounds()));
                assertTrue(chatBounds.getMaxX() <= 640 && chatBounds.getMaxY() <= 900, "채팅이 화면 안: " + chatBounds);
                assertTrue(view.lookupAll(".scroll-pane").isEmpty());
                capture(scene, "game");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void escapeOpensAndClosesMultiplayerSettings() throws Exception {
        onFx(() -> {
            var screen = new java.util.concurrent.atomic.AtomicReference<javafx.scene.Parent>();
            var channel = new FakeConnectionChannel();
            var launcher = new com.team10.tetris.multi.MultiGameScreenLauncher(screen::set, GameKeyBindings.defaults(), false)
                    .withSettingsWindow(new com.team10.tetris.settings.GameSettings(), mode -> { });
            launcher.start(channel, 1, new MatchStart(VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.NORMAL),
                    List.of(new PlayerInfo(1, "SEOUL", true, false, false),
                            new PlayerInfo(2, "MINJI", false, false, false),
                            new PlayerInfo(3, "HAN", false, false, false))),
                    new com.team10.tetris.multi.MultiGameLauncher.Exit() {
                        public void returnToLobby() { }
                        public void leave() { }
                    });
            Stage stage = new Stage();
            Scene scene = new Scene(screen.get(), 640, 900);
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                pressEscape(screen.get());
                settle(scene);
                Node notice = screen.get().lookup("#p2p-settings-running");
                assertTrue(notice.isVisible());
                pressEscape(notice);
                assertEquals(null, screen.get().lookup("#p2p-settings-running"));
                pressEscape(screen.get());
                settle(scene);
                ((javafx.scene.control.Button) screen.get().lookup("#p2p-resume")).fire();
                assertEquals(null, screen.get().lookup("#p2p-settings-running"));
                pressEscape(screen.get());
                settle(scene);
                ((javafx.scene.control.Button) screen.get().lookup("#p2p-forfeit")).fire();
                ((javafx.scene.control.Button) screen.get().lookup("#p2p-forfeit-yes")).fire();
                assertEquals(1, channel.sentMessages().stream()
                        .filter(com.team10.tetris.multi.MultiProtocol.ToppedOut.class::isInstance).count());
                assertTrue(screen.get().lookup("#p2p-settings-running") == null);
            } finally {
                stage.close();
            }
        });
    }

    private static void pressEscape(Node target) {
        target.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,
                "", "", javafx.scene.input.KeyCode.ESCAPE, false, false, false, false));
    }

    @Test
    void attacksAndTheFinalStandingsFitThePortraitScreen() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            List<PlayerInfo> players = List.of(new PlayerInfo(1, "SEOUL", true, false, false),
                    new PlayerInfo(2, "MINJI", false, false, false), new PlayerInfo(3, "HAN", false, false, false),
                    new PlayerInfo(4, "DOHA", false, false, false));
            MultiMatch match = new MultiMatch(channel, 1,
                    new MatchStart(VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.HARD), players));
            match.install();
            MultiGameView view = new MultiGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
            class TestClip implements com.team10.tetris.ui.FinishClip {
                private final javafx.scene.layout.Region layer = new javafx.scene.layout.Region();
                private Runnable done;
                private int plays;
                TestClip() { layer.setVisible(false); }
                public javafx.scene.layout.Region view() { return layer; }
                public boolean playing() { return done != null; }
                public void play(Runnable callback) { plays++; layer.setVisible(true); done = callback; }
                public void skip() {
                    var callback = done;
                    done = null;
                    layer.setVisible(false);
                    if (callback != null) callback.run();
                }
            }
            var clip = new TestClip();
            view.setFinishClip(clip);
            view.setAttackVolume(() -> 0);
            Stage stage = new Stage();
            Scene scene = new Scene(view, 640, 900);
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                GameEngine other = new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL));
                List<Boolean> row = new java.util.ArrayList<>(java.util.Collections.nCopies(Board.WIDTH, true));
                row.set(3, false);
                Pane preview = (Pane) view.lookup("#multi-attack-preview");
                Canvas cells = (Canvas) preview.getChildren().stream().filter(Canvas.class::isInstance)
                        .findFirst().orElseThrow();
                var emptyPreview = cells.snapshot(null, null).getPixelReader();
                channel.receiveFromPeer(new IncomingAttack(3, new AttackLines(
                        java.util.Collections.nCopies(AttackLines.MAX_PENDING_LINES, row))));
                view.redraw();
                assertTrue(preview.getChildren().stream().filter(Label.class::isInstance).map(Label.class::cast)
                        .anyMatch(label -> label.getText().equals("10 / 10줄")));
                var fullPreview = cells.snapshot(null, null).getPixelReader();
                double cell = cells.getWidth() / Board.WIDTH;
                for (int i = 0; i < AttackLines.MAX_PENDING_LINES; i++) {
                    int y = (int) ((i + 0.5) * cell);
                    int holeX = (int) (3.5 * cell);
                    int blockX = (int) (4.5 * cell);
                    assertEquals(emptyPreview.getArgb(holeX, y), fullPreview.getArgb(holeX, y));
                    assertTrue(emptyPreview.getArgb(blockX, y) != fullPreview.getArgb(blockX, y));
                }

                other.receiveAttack(new AttackLines(List.of(row, row, row)));
                channel.receiveFromPeer(new PlayerBoard(2, 0, other.snapshot()));
                channel.receiveFromPeer(new PlayerBoard(3, 0, other.snapshot()));
                channel.receiveFromPeer(new AttackRouted(1, 2, 3));
                channel.receiveFromPeer(new AttackRouted(3, 1, 2));
                var effect = view.lookupAll("*").stream().filter(com.team10.tetris.ui.AttackFx.class::isInstance)
                        .map(com.team10.tetris.ui.AttackFx.class::cast).findFirst().orElseThrow();
                int running = effect.running();
                assertTrue(running > 0);
                view.redraw();
                assertEquals(running, effect.running(), "같은 공격은 다시 재생되지 않는다");
                channel.receiveFromPeer(new PlayerOut(4, 4, false));
                view.redraw();
                settle(scene);
                List<String> texts = view.lookupAll(".label").stream().filter(Node::isVisible).map(n -> ((Label) n).getText()).toList();
                assertTrue(texts.contains("생존 3 / 4"), texts.toString());
                assertTrue(texts.stream().anyMatch(x -> x.startsWith("받은 공격")), texts.toString());
                assertInside(scene, view, "game");
                capture(scene, "game-attack");

                channel.receiveFromPeer(new MatchEnd(List.of(new Standing(2, "MINJI", 1, 900),
                        new Standing(1, "SEOUL", 2, 700), new Standing(3, "HAN", 3, 300), new Standing(4, "DOHA", 4, 100))));
                view.redraw();
                assertEquals(1, clip.plays);
                assertTrue(clip.playing());
                assertTrue(view.lookupAll(".p2p-result-title").isEmpty());
                view.fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
                        javafx.scene.input.KeyCode.ENTER, false, false, false, false));
                assertFalse(clip.playing());
                settle(scene);
                Node title = view.lookupAll(".p2p-result-title").stream().findFirst().orElseThrow();
                var panel = d(view, title.getParent().localToScene(title.getParent().getLayoutBounds()));
                assertEquals(60, panel.getMinX(), 2, "결과 창은 세로 화면 가운데: " + panel);
                assertTrue(panel.getMinY() >= 20 && panel.getMaxY() <= 880, "결과 창이 화면 안: " + panel);
                capture(scene, "result");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void unsentHostIpAndRoomCodeSurviveRotatingTheWindow() throws Exception {
        onFx(() -> {
            MultiConnectFlow flow = new MultiConnectFlow(NO_NETWORK, null);
            MultiConnectScreen view = new MultiConnectScreen(flow, () -> { });
            // 창 크기 대신 같은 장면 안에서 화면의 크기를 직접 바꿔 가로↔세로를 실제로 오간다.
            javafx.scene.layout.Pane host = new javafx.scene.layout.Pane(view);
            new Scene(host, 1000, 1000);
            view.setPrefSize(640, 900);
            for (int pass = 0; pass < 3; pass++) { host.applyCss(); host.layout(); }
            flow.chooseJoin("손님");
            for (int pass = 0; pass < 3; pass++) { host.applyCss(); host.layout(); }
            var fields = view.lookupAll(".p2p-input").stream().map(n -> (javafx.scene.control.TextField) n).toList();
            assertEquals(2, fields.size(), "방장 IP와 방 코드 입력칸");
            fields.get(0).setText("192.168.0.77");
            fields.get(1).setText("123456");
            view.setPrefSize(960, 640);
            for (int pass = 0; pass < 3; pass++) { host.applyCss(); host.layout(); }
            assertEquals(960, view.getWidth(), 1, "화면이 실제로 가로로 바뀐다");
            var again = view.lookupAll(".p2p-input").stream().map(n -> (javafx.scene.control.TextField) n).toList();
            assertNotSame(fields.get(0), again.get(0), "가로 배치로 다시 그려 입력칸이 새로 만들어진다");
            assertEquals("192.168.0.77", again.get(0).getText(), "가로로 돌려도 방장 IP가 남는다");
            assertEquals("123456", again.get(1).getText(), "가로로 돌려도 방 코드가 남는다");
        });
    }

    @Test
    void layoutHoldsWhenTheWindowIsShrunkBelowTheDesignSize() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            MultiLobbyFlow flow = new MultiLobbyFlow(channel, 1, null, (c, id, start, exit) -> { });
            MultiLobbyScreen view = new MultiLobbyScreen(flow);
            flow.start();
            channel.receiveFromPeer(new Roster(List.of(new PlayerInfo(1, "SEOUL", true, false, true),
                    new PlayerInfo(2, "MINJI", false, true, true), new PlayerInfo(3, "HAN", false, false, true)),
                    VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), false));
            Stage stage = new Stage();
            Scene scene = new Scene(view, 512, 720); // 화면 높이가 낮아 시안이 0.8배로 줄어든 창
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                Node chat = view.lookup(".chat-panel");
                var chatBounds = d(view, chat.localToScene(chat.getLayoutBounds()));
                assertEquals(24, chatBounds.getMinX(), 2, "줄어든 창에서도 시안 좌표 x=24: " + chatBounds);
                assertEquals(742, chatBounds.getMinY(), 2);
            } finally {
                stage.close();
            }
        });
    }
}
