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
import com.team10.tetris.multi.MultiConnector;
import com.team10.tetris.multi.MultiLobbyFlow;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.Roster;
import com.team10.tetris.multi.MultiServer;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.FakeConnectionChannel;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/** 다인 대전 세로 시안(I-P21 접속 · I-P22 대기실, 640×900). 캡처는 build/ui-smoke/multi-portrait-*.png */
@Tag("ui")
class MultiPortraitUiTest {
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
        var b = node.localToScene(node.getBoundsInLocal());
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
                var host = buttons.get(0).localToScene(buttons.get(0).getBoundsInLocal());
                var guest = buttons.get(1).localToScene(buttons.get(1).getBoundsInLocal());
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
                var chatBounds = chat.localToScene(chat.getLayoutBounds());
                assertEquals(24, chatBounds.getMinX(), 2);
                assertTrue(chatBounds.getMaxY() <= 900 && chatBounds.getWidth() > 560, "채팅 띠: " + chatBounds);
                var rows = view.lookupAll(".p2p-player-row").stream().toList();
                assertEquals(4, rows.size(), "참가자 칸 4개(빈 자리 포함)");
                var first = rows.get(0).localToScene(rows.get(0).getBoundsInLocal());
                assertTrue(first.getWidth() > 500, "참가자 줄은 화면 너비: " + first);
                Region settings = (Region) view.lookupAll(".p2p-card").stream().reduce((a, b) -> b).orElseThrow();
                var settingsBounds = settings.localToScene(settings.getLayoutBounds());
                assertTrue(settingsBounds.getMaxY() <= chatBounds.getMinY(), "설정 판은 채팅 위: " + settingsBounds);
                assertInside(scene, view, "lobby");
                capture(scene, "lobby");
            } finally {
                stage.close();
            }
        });
    }
}
