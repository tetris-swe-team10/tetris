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
                        .filter(node -> ((Button) node).getText().equals("처음 화면으로")).findFirst().orElseThrow();
                startButton.fire();
                assertEquals(1, start.get());
            } finally {
                stage.close();
            }
        });
    }

    private static java.util.List<javafx.scene.canvas.Canvas> canvases(Node root) {
        java.util.List<javafx.scene.canvas.Canvas> found = new java.util.ArrayList<>();
        if (root instanceof javafx.scene.canvas.Canvas canvas) found.add(canvas);
        if (root instanceof javafx.scene.Parent parent)
            for (Node child : parent.getChildrenUnmodifiable()) found.addAll(canvases(child));
        return found;
    }

    @Test
    void portraitWindowFollowsTheFigmaI_P4LayoutAndTheResultPanelIsCentered() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                LinkedFakeChannels link = new LinkedFakeChannels();
                VersusConfig config = VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.NORMAL);
                P2pMatch server = new P2pMatch(link.server(), P2pRole.SERVER, config);
                P2pMatch client = new P2pMatch(link.client(), P2pRole.CLIENT, config);
                server.install();
                client.install();
                P2pGameView view = new P2pGameView(server, new CanvasBoardRenderer(), settings(), mode -> { },
                        () -> { }, () -> { });
                Scene scene = new Scene(view, 640, 900);
                stage.setScene(scene);
                stage.show();
                view.applyCss(); view.layout(); view.redraw(); view.applyCss(); view.layout();

                Node myBoard = canvases(view).stream().filter(n -> n.getWidth() == 240).findFirst().orElseThrow();
                var mine = myBoard.localToScene(myBoard.getBoundsInLocal());
                double fit = Math.min(scene.getWidth() / 640, scene.getHeight() / 900);
                double leftMargin = (scene.getWidth() - 640 * fit) / 2;
                double topMargin = (scene.getHeight() - 900 * fit) / 2;
                assertEquals(240 * 1.18 * fit, mine.getWidth(), 3, "실제 장면 크기로 줄인 보드: " + mine);
                assertEquals(leftMargin + 28.4 * fit, mine.getMinX(), 2);
                Node peerBoard = canvases(view).stream().filter(n -> n.getWidth() == 160).findFirst().orElseThrow();
                var peer = peerBoard.localToScene(peerBoard.getBoundsInLocal());
                assertTrue(peer.getMinX() >= leftMargin + 350 * fit && peer.getMinY() >= topMargin + 480 * fit, "상대 보드는 오른쪽 아래: " + peer);
                assertTrue(peer.getMaxX() <= scene.getWidth() && peer.getMaxY() <= scene.getHeight(), "화면 안: " + peer);
                var texts = labels(view);
                assertTrue(texts.contains("SCORE") && texts.contains("LINES") && texts.contains("000000"), "SCORE·LINES가 따로 보인다: " + texts);
                Node score = view.lookupAll(".label").stream().filter(n -> ((Label) n).getText().startsWith("점수 ")).findFirst().orElseThrow();
                assertTrue(!score.isVisible() || score.localToScene(score.getBoundsInLocal()).getMinX() >= leftMargin + 350 * fit,
                        "내 점수 한 줄은 세로에서 숨고 상대 점수만 오른쪽에 남는다");
                Label clock = (Label) view.lookupAll(".p2p-portrait-clock").stream().findFirst().orElseThrow();
                assertTrue(clock.isVisible() && clock.getText().equals("02:00"), "시간제한이면 남은 시간이 보인다");
                capture(scene, "portrait");

                topOut(client);
                server.advance(P2pMatch.TOP_OUT_GRACE_MS);
                view.redraw();
                view.applyCss(); view.layout();
                Node panel = view.lookupAll(".button").stream()
                        .filter(n -> ((Button) n).getText().replaceFirst("^▶ ", "").equals("대기실로")).findFirst().orElseThrow()
                        .getParent();
                var panelBounds = panel.localToScene(panel.getLayoutBounds());
                assertEquals(leftMargin + 70 * fit, panelBounds.getMinX(), 3, "결과 창은 축소된 시안의 가운데: " + panelBounds);
                assertEquals(topMargin + 220 * fit, panelBounds.getMinY(), 3);
                capture(scene, "portrait-result");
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
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                view.redraw();
                assertTrue(labels(view).contains("상대 화면을 기다리는 중"));
                assertTrue(labels(view).stream().anyMatch(text -> text.equals("02:00")));

                link.client().close();
                view.redraw();
                System.out.println("[8-26] opponent disconnects during the game -> disconnect message on game screen: "
                        + (labels(view).contains("상대와의 연결이 끊겼습니다.") ? "SHOWN" : "NOT shown"));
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
                for (String removed : List.of("기본 낙하 속도", "화면 흔들림", "데모 모드", "데모 아이템 지급 간격", "스코어보드")) {
                    assertFalse(texts.contains(removed), removed + "은 P2P 설정 창에 없음");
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

                // 창에서 키를 바꾸고 저장하면 닫은 뒤 그 키로 조작한다.
                settings.setKeyBindings(new GameKeyBindings(java.util.Map.of(
                        GameCommand.LEFT, KeyCode.A, GameCommand.RIGHT, KeyCode.D,
                        GameCommand.ROTATE, KeyCode.W, GameCommand.DOWN, KeyCode.S)));
                button(view, "save-settings").fire();
                press(scene, KeyCode.ESCAPE);
                assertFalse(view.menuOpen(), "ESC로 닫기");
                int before = client.mySnapshot().currentBlock().col();
                press(scene, KeyCode.A);
                assertEquals(before - 1, client.mySnapshot().currentBlock().col(), "바꾼 키 적용");
                assertTrue(labels(view).stream().anyMatch(text -> text.startsWith("A D 이동")), "키 안내도 갱신");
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
