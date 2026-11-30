package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.chat.ChatEmoji;
import com.team10.tetris.chat.ChatPanel;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.multi.MultiGameView;
import com.team10.tetris.multi.MultiLobbyFlow;
import com.team10.tetris.multi.MultiMatch;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.Roster;
import com.team10.tetris.multi.RoomChat;
import com.team10.tetris.multi.RoomChatFeed;
import com.team10.tetris.multi.RoomChatSession;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

/** 다인 대전의 채팅: 대기실·게임 화면에 채팅이 있고, 끄기/켜기가 보이게 동작한다. 캡처는 build/ui-smoke/multi-chat-*.png */
@Tag("ui")
public class MultiChatUiTest {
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

    private static void settle(Scene scene) {
        for (int i = 0; i < 3; i++) { scene.getRoot().applyCss(); scene.getRoot().layout(); }
    }

    private static void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void capture(Scene scene, String name) throws Exception {
        var image = scene.snapshot(null);
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        BufferedImage png = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/multi-chat-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }


    /** 채팅 버튼 위에 쌓인 층(첫 층 뒤의 일반 층)이 빈 곳의 마우스를 가로채면 버튼을 누를 수 없다. */
    public static void assertTopLayerLetsClicksThrough(javafx.scene.layout.BorderPane view) {
        var layers = ((com.team10.tetris.ui.DesignStage) view.getCenter()).getChildren().stream()
                .filter(n -> n.getClass() == javafx.scene.layout.Pane.class && !n.isMouseTransparent()).toList();
        assertTrue(layers.size() >= 2, "채팅 층과 그 위 층이 있다");
        for (Node above : layers.subList(1, layers.size())) {
            assertFalse(above.isPickOnBounds(), "채팅 위의 층은 빈 곳 마우스를 가로채지 않는다");
        }
    }

    private static List<String> lines(ChatPanel panel) {
        return panel.messageArea().getChildren().stream().map(n -> ((Label) n).getText()).toList();
    }

    private static final List<PlayerInfo> ROSTER = List.of(new PlayerInfo(1, "방장", true, false, true),
            new PlayerInfo(2, "가나다", false, true, true), new PlayerInfo(3, "라마", false, false, true));

    @Test
    void lobbyChatShowsSendsAndMutesEvenOldLines() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            MultiLobbyFlow flow = new MultiLobbyFlow(channel, 1, null, (c, id, start, exit) -> { });
            MultiLobbyScreen view = new MultiLobbyScreen(flow);
            flow.start();
            channel.receiveFromPeer(new Roster(ROSTER, VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), false));
            Stage stage = new Stage();
            Scene scene = new Scene(view, 960, 640);
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                ChatPanel panel = (ChatPanel) view.lookup(".chat-panel");
                assertNotNull(panel, "다인 대기실에도 채팅 띠가 있다");
                var bounds = panel.localToScene(panel.getLayoutBounds());
                assertTrue(bounds.getMaxY() <= 640 && bounds.getMinX() >= 0, "채팅 띠가 화면 안에 있다: " + bounds);

                channel.receiveFromPeer(new RoomChat.Event(1, 2, "가나다", "안녕하세요", null));
                settle(scene);
                assertTrue(lines(panel).contains("가나다 : 안녕하세요"), lines(panel).toString());

                press(view, KeyCode.T);
                assertTrue(panel.isTyping(), "T로 입력");
                panel.inputField().setText("반가워요");
                panel.inputField().fireEvent(new javafx.event.ActionEvent());
                assertTrue(channel.sentMessages().contains(new RoomChat.Send("반가워요", null)), "서버로 글을 보낸다");

                channel.receiveFromPeer(new RoomChat.Event(2, 1, "방장", "반가워요", null));
                settle(scene);
                capture(scene, "lobby");

                panel.muteButton().fire();
                settle(scene);
                assertEquals("채팅 켜기", panel.muteButton().getText());
                assertEquals(List.of("방장 : 반가워요"), lines(panel), "끄면 이미 와 있던 상대 글도 숨기고 내 글만 남는다");
                channel.receiveFromPeer(new RoomChat.Event(3, 3, "라마", "껐는데도?", null));
                settle(scene);
                assertEquals(List.of("방장 : 반가워요"), lines(panel), "끈 동안 온 글은 보이지 않는다");

                panel.muteButton().fire();
                settle(scene);
                assertEquals("채팅 끄기", panel.muteButton().getText());
                assertTrue(lines(panel).contains("가나다 : 안녕하세요"), "켜면 끄기 전에 온 글이 다시 보인다");

                Thread.sleep(1100); // 글·이모티콘은 합쳐 1초에 한 번
                press(view, KeyCode.F5);
                assertTrue(channel.sentMessages().stream().anyMatch(m -> m instanceof RoomChat.Send s
                        && ChatEmoji.FIRE.serverId().equals(s.emoji())), "F5는 불 이모티콘");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void gameChatOpensWithEnterOrClickAndBlocksGameKeysWhileTyping() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            RoomChatSession session = new RoomChatSession(channel);
            session.enterRoom("p2p", 1);
            List<PlayerInfo> players = List.of(new PlayerInfo(1, "방장", true, false, false),
                    new PlayerInfo(2, "가나다", false, false, false), new PlayerInfo(3, "라마", false, false, false));
            MultiMatch match = new MultiMatch(session, 1, new MatchStart(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), players));
            match.install();
            MultiGameView view = new MultiGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(),
                    () -> { }, () -> { }, new RoomChatFeed(session));
            Stage stage = new Stage();
            Scene scene = new Scene(view, 960, 640);
            stage.setScene(scene);
            stage.show();
            try {
                settle(scene);
                view.requestFocus();
                ChatPanel panel = (ChatPanel) view.lookup(".chat-panel");
                assertNotNull(panel, "다인 게임 화면에도 채팅이 있다");
                var bounds = panel.localToScene(panel.getLayoutBounds());
                assertTrue(bounds.getMaxX() <= 960 && bounds.getMaxY() <= 640, "화면 안: " + bounds);
                assertFalse(panel.inputField().isVisible(), "평소에는 입력칸이 닫혀 있다");
                assertTopLayerLetsClicksThrough(view);

                press(view, KeyCode.ENTER);
                assertTrue(panel.isTyping(), "Enter로 입력 시작");
                press(panel.inputField(), KeyCode.LEFT);
                panel.inputField().setText("굿게임");
                panel.inputField().fireEvent(new javafx.event.ActionEvent());
                assertTrue(channel.sentMessages().contains(new RoomChat.Send("굿게임", null)), "게임 중에도 글을 보낸다");
                assertFalse(panel.isTyping(), "보내면 입력칸이 닫힌다");

                // 마우스로 안내 글을 눌러도 입력칸이 열린다.
                panel.hintLabel().fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
                        false, false, false, false, true, false, false, true, false, false, null));
                assertTrue(panel.isTyping(), "안내 글 클릭으로도 입력을 연다");
                press(panel.inputField(), KeyCode.ESCAPE);
                assertFalse(panel.isTyping());

                channel.receiveFromPeer(new RoomChat.Event(1, 2, "가나다", "화이팅", null));
                channel.receiveFromPeer(new RoomChat.Event(2, 1, "방장", "굿게임", null));
                view.redraw();
                settle(scene);
                assertTrue(lines(panel).contains("가나다 : 화이팅"), lines(panel).toString());
                capture(scene, "game");

                panel.muteButton().fire();
                settle(scene);
                assertEquals("채팅 켜기", panel.muteButton().getText());
                assertEquals(List.of("방장 : 굿게임"), lines(panel), "끄면 상대 글이 사라진다");
                capture(scene, "game-muted");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void twoPlayerMuteAlsoHidesLinesThatAlreadyArrived() throws Exception {
        onFx(() -> {
            com.team10.tetris.net.LinkedFakeChannels link = new com.team10.tetris.net.LinkedFakeChannels();
            com.team10.tetris.chat.ChatSession mine = new com.team10.tetris.chat.ChatSession(link.server());
            com.team10.tetris.chat.ChatSession peer = new com.team10.tetris.chat.ChatSession(link.client());
            ChatPanel panel = ChatPanel.lobby(mine, () -> { });
            Stage stage = new Stage();
            Scene scene = new Scene(panel);
            stage.setScene(scene);
            stage.show();
            try {
                peer.sendText("안녕");
                settle(scene);
                assertEquals(List.of("상대 : 안녕"), lines(panel));
                panel.muteButton().fire();
                settle(scene);
                assertEquals(List.of(), lines(panel), "끄면 이미 와 있던 상대 글도 안 보인다");
                panel.muteButton().fire();
                settle(scene);
                assertEquals(List.of("상대 : 안녕"), lines(panel), "켜면 다시 보인다");
            } finally {
                stage.close();
            }
        });
    }
}
