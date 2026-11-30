package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.net.LobbyState;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.ReadyChanged;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/** 대기실 화면: 서버·클라이언트 표시, 키보드 준비, 여러 창 크기. 캡처는 build/ui-smoke/p2p-lobby-*.png */
@Tag("ui")
class P2pLobbyScreenTest {

    private static void startFx() {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
    }

    private static void onFx(ThrowingRunnable body) throws Exception {
        startFx();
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

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static java.util.List<String> labelTexts(Node root) {
        return root.lookupAll(".label").stream()
                .map(node -> ((javafx.scene.control.Label) node).getText()).toList();
    }

    private static void settle(Scene scene) {
        for (int i = 0; i < 3; i++) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    private static void press(Scene scene, KeyCode code) {
        Node target = scene.getFocusOwner() == null ? scene.getRoot() : scene.getFocusOwner();
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void capture(Scene scene, String name) throws Exception {
        WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        BufferedImage png = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/p2p-lobby-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    private static final P2pGameLauncher NO_GAME = (ConnectionChannel channel, P2pRole role, VersusConfig config,
            P2pGameLauncher.Exit exit) -> channel.setOnMessage(message -> { });

    @Test
    void serverChoosesSettingsAndReadiesWithKeyboard() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                FakeConnectionChannel channel = new FakeConnectionChannel();
                P2pLobbyFlow flow = new P2pLobbyFlow(channel, P2pRole.SERVER, NO_GAME);
                P2pLobbyScreen screen = new P2pLobbyScreen(flow);
                Scene scene = new Scene(screen, 960, 640);
                stage.setScene(scene);
                stage.show();
                flow.start();
                screen.focusDefault();
                settle(scene);

                assertEquals("게임 시작 준비", ((Button) scene.getFocusOwner()).getText());
                press(scene, KeyCode.ENTER);
                assertTrue(flow.myReady());
                assertEquals("준비 취소", ((Button) scene.getFocusOwner()).getText());
                channel.receiveFromPeer(new ReadyChanged(false));
                settle(scene);
                capture(scene, "server-ready");

                Button item = (Button) screen.lookupAll(".p2p-chip").stream()
                        .filter(node -> ((Button) node).getText().equals("아이템")).findFirst().orElseThrow();
                item.requestFocus();
                press(scene, KeyCode.ENTER);
                assertEquals(VersusRule.ITEM, flow.config().rule());
                assertFalse(flow.myReady(), "설정을 바꾸면 준비가 풀림");

                press(scene, KeyCode.ESCAPE);
                assertFalse(channel.state() == com.team10.tetris.net.ConnectionState.CONNECTED);
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void portraitLobbyStacksThePanelsAndPutsBothPlayersOnOneRow() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                FakeConnectionChannel channel = new FakeConnectionChannel();
                P2pLobbyFlow flow = new P2pLobbyFlow(channel, P2pRole.SERVER, NO_GAME);
                P2pLobbyScreen screen = new P2pLobbyScreen(flow);
                Scene scene = new Scene(screen, 640, 900);
                stage.setScene(scene);
                stage.show();
                flow.start();
                screen.focusDefault();
                settle(scene);
                var cards = new java.util.ArrayList<>(screen.lookupAll(".p2p-card"));
                assertEquals(2, cards.size());
                var settings = cards.get(0).localToScene(cards.get(0).getLayoutBounds());
                var players = cards.get(1).localToScene(cards.get(1).getLayoutBounds());
                assertTrue(players.getMinY() >= settings.getMaxY(), "준비 상태 판이 대전 설정 판 아래에 있다");
                var rows = new java.util.ArrayList<>(screen.lookupAll(".p2p-player-row"));
                assertEquals(2, rows.size());
                var mine = rows.get(0).localToScene(rows.get(0).getLayoutBounds());
                var peer = rows.get(1).localToScene(rows.get(1).getLayoutBounds());
                assertEquals(mine.getMinY(), peer.getMinY(), 1, "두 사람이 한 줄에 나란히");
                assertTrue(peer.getMinX() >= mine.getMaxX(), "상대가 오른쪽");
                capture(scene, "server-640x900");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void clientSeesServerSettingsReadOnly() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                FakeConnectionChannel channel = new FakeConnectionChannel();
                P2pLobbyFlow flow = new P2pLobbyFlow(channel, P2pRole.CLIENT, NO_GAME);
                P2pLobbyScreen screen = new P2pLobbyScreen(flow);
                Scene scene = new Scene(screen, 960, 640);
                stage.setScene(scene);
                stage.show();
                flow.start();
                channel.receiveFromPeer(new LobbyState(VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.HARD), true, false, true));
                settle(scene);

                assertTrue(screen.lookupAll(".p2p-chip").isEmpty(), "클라이언트는 선택지 없음");
                assertTrue(screen.lookupAll(".p2p-setting-value").stream()
                        .anyMatch(node -> ((javafx.scene.control.Label) node).getText().equals("시간제한 120초 · Hard")));
                assertTrue(labelTexts(screen).contains("지연 0ms"), "지연 표시");
                capture(scene, "client");

                // 랙이면 안내가 보이고, 정상으로 돌아오면 사라진다 (D-013).
                channel.changeState(com.team10.tetris.net.ConnectionState.LAGGING);
                settle(scene);
                System.out.println("[8-25] connection state LAGGING -> lobby lag warning: " + (labelTexts(screen).stream()
                        .anyMatch(text -> text.startsWith("연결이 느립니다")) ? "SHOWN" : "NOT shown"));
                assertTrue(labelTexts(screen).stream().anyMatch(text -> text.startsWith("연결이 느립니다")));
                capture(scene, "client-lagging");
                channel.changeState(com.team10.tetris.net.ConnectionState.CONNECTED);
                settle(scene);
                System.out.println("[8-25] connection state CONNECTED -> lobby lag warning: " + (labelTexts(screen).stream()
                        .anyMatch(text -> text.startsWith("연결이 느립니다")) ? "still shown" : "HIDDEN"));
                assertFalse(labelTexts(screen).stream().anyMatch(text -> text.startsWith("연결이 느립니다")));
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void layoutIsCenteredAndScalesWithWindowSize() throws Exception {
        onFx(() -> {
            double baseTitle = -1;
            for (int[] size : new int[][] {{960, 640}, {1920, 1080}, {1280, 720}, {640, 480}, {640, 900}}) {
                Stage stage = new Stage();
                try {
                    FakeConnectionChannel channel = new FakeConnectionChannel();
                    P2pLobbyFlow flow = new P2pLobbyFlow(channel, P2pRole.SERVER, NO_GAME);
                    P2pLobbyScreen screen = new P2pLobbyScreen(flow);
                    Scene scene = new Scene(screen, size[0], size[1]);
                    stage.setScene(scene);
                    stage.show();
                    flow.start();
                    settle(scene);
                    String name = size[0] + "x" + size[1];

                    assertTrue(screen.lookupAll(".scroll-pane").isEmpty(), name + " 스크롤 없음");
                    for (Node button : screen.lookupAll(".button")) {
                        var b = button.localToScene(button.getBoundsInLocal());
                        assertTrue(b.getMinX() >= 0 && b.getMaxX() <= size[0], name + " 버튼 가로 범위");
                        assertTrue(b.getMinY() >= 0 && b.getMaxY() <= size[1], name + " 버튼 세로 범위");
                    }
                    capture(scene, name);
                } finally {
                    stage.close();
                }
            }
        });
    }

    @Test
    void lobbyShowsTheAddressOfTheConnectedPeer() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            channel.setRemoteAddress("192.168.0.5");
            P2pLobbyFlow flow = new P2pLobbyFlow(channel, P2pRole.SERVER, (c, role, config, exit) -> { });
            P2pLobbyScreen lobby = new P2pLobbyScreen(flow);
            flow.start();
            Scene scene = new Scene(lobby, 960, 640);
            settle(scene);
            assertTrue(lobby.lookupAll(".label").stream().anyMatch(n -> ((javafx.scene.control.Label) n).getText().equals("상대 주소 192.168.0.5")),
                    "엉뚱한 PC가 먼저 접속했는지 알 수 있게 상대 주소를 보여 준다");
        });
    }

    /** 게임 화면 대신 시작과 복귀만 기록하는 가짜 시작기. */
    private static final class RecordingLauncher implements P2pGameLauncher {
        Exit exit;
        int starts;

        @Override
        public void start(com.team10.tetris.net.ConnectionChannel channel, P2pRole role,
                com.team10.tetris.game.versus.VersusConfig config, Exit exit) {
            this.exit = exit;
            starts++;
        }
    }

    @Test
    void gameStartAndReturnToLobbyFollowTheLauncher() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                Scene scene = new Scene(new javafx.scene.layout.StackPane(), 960, 640);
                stage.setScene(scene);
                stage.show();
                FakeConnectionChannel channel = new FakeConnectionChannel();
                RecordingLauncher launcher = new RecordingLauncher();
                P2pLobbyFlow flow = new P2pLobbyFlow(channel, P2pRole.SERVER, launcher);
                P2pLobbyScreen lobby = new P2pLobbyScreen(flow);
                flow.setOnReturnToLobby(() -> scene.setRoot(lobby));
                scene.setRoot(lobby);
                flow.start();

                flow.toggleReady();
                channel.receiveFromPeer(new ReadyChanged(true));
                assertEquals(1, launcher.starts, "둘 다 준비하면 게임이 시작된다");
                assertTrue(flow.inGame());
                launcher.exit.returnToLobby();
                assertSame(lobby, scene.getRoot());
                assertFalse(flow.inGame());

                // 상대가 아직 결과 화면이면 준비 버튼이 잠기고 이유가 보인다.
                settle(scene);
                Button ready = (Button) lobby.lookupAll(".p2p-primary-button").iterator().next();
                assertEquals("상대를 기다리는 중", ready.getText());
                assertTrue(ready.isDisabled());
                capture(scene, "waiting-peer");

                channel.receiveFromPeer(new ReadyChanged(false));
                settle(scene);
                Button enabled = (Button) lobby.lookupAll(".p2p-primary-button").iterator().next();
                assertEquals("게임 시작 준비", enabled.getText());
                assertFalse(enabled.isDisabled());
            } finally {
                stage.close();
            }
        });
    }
}
