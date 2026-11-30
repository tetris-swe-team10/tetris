package com.team10.tetris.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.LinkedFakeChannels;
import com.team10.tetris.net.P2pGameLauncher;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.net.ReadyChanged;
import com.team10.tetris.p2p.P2pGameView;
import com.team10.tetris.p2p.P2pMatch;
import com.team10.tetris.screen.p2p.P2pLobbyFlow;
import com.team10.tetris.screen.p2p.P2pLobbyScreen;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 대기실·게임 화면의 채팅. 캡처는 build/ui-smoke/chat-*.png */
@Tag("ui")
class ChatUiTest {
    private static final P2pGameLauncher NO_GAME = (ConnectionChannel channel, P2pRole role, VersusConfig config,
            P2pGameLauncher.Exit exit) -> channel.setOnMessage(message -> { });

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
        WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        BufferedImage png = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/chat-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    private static List<String> lines(ChatPanel panel) {
        return panel.messageArea().getChildren().stream().map(n -> ((Label) n).getText()).toList();
    }

    @Test
    void lobbyShowsRecentMessagesAndSendsWithoutLeavingOnEsc() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                AtomicLong now = new AtomicLong(1_000_000);
                LinkedFakeChannels link = new LinkedFakeChannels();
                ChatSession mine = new ChatSession(link.server(), now::get);
                ChatSession peer = new ChatSession(link.client(), now::get);
                P2pLobbyFlow flow = new P2pLobbyFlow(mine, P2pRole.SERVER, NO_GAME);
                P2pLobbyScreen screen = new P2pLobbyScreen(flow, mine);
                Scene scene = new Scene(screen, 960, 640);
                stage.setScene(scene);
                stage.show();
                flow.start();
                screen.focusDefault();
                settle(scene);
                ChatPanel panel = (ChatPanel) screen.lookup(".chat-panel");
                assertNotNull(panel, "대기실에 채팅 띠가 있다");
                assertEquals(6, panel.emojiButtons().size());

                for (String text : new String[] {"안녕하세요", "준비되면 눌러 주세요", "오늘 한 판만 해요", "가나다라마바사 ".repeat(8)}) {
                    peer.sendText(text);
                    now.addAndGet(ChatSession.MIN_INTERVAL_MS);
                }
                peer.sendEmoji(ChatEmoji.THUMBS_UP);
                settle(scene);
                assertFalse(lines(panel).isEmpty());
                assertTrue(lines(panel).get(lines(panel).size() - 1).contains(ChatEmoji.THUMBS_UP.glyph()), "가장 최근 것이 맨 아래");
                double bottom = 0;
                for (Node line : panel.messageArea().getChildren()) bottom = Math.max(bottom, line.getBoundsInParent().getMaxY());
                assertTrue(bottom <= panel.messageArea().getPrefHeight() + 0.5, "보이는 글은 칸 안에 온전히 들어간다(잘림 없음)");
                capture(scene, "lobby");

                press(screen, KeyCode.T);
                assertTrue(panel.isTyping(), "T로 입력칸에 포커스");
                panel.inputField().setText("반가워요");
                press(panel.inputField(), KeyCode.ESCAPE);
                assertTrue(flow.canToggleReady() && channelConnected(mine), "입력 중 Esc는 대기실을 나가지 않는다");
                assertFalse(panel.isTyping());

                press(screen, KeyCode.T);
                peer.send(new ReadyChanged(true));
                settle(scene);
                assertTrue(panel.isTyping(), "상대가 준비를 바꿔 화면이 다시 그려져도 입력 포커스를 유지");
                assertEquals("반가워요", panel.inputField().getText());
                panel.inputField().fireEvent(new javafx.event.ActionEvent());
                assertEquals("반가워요", peer.entries().get(peer.entries().size() - 1).text());
                assertEquals("", panel.inputField().getText(), "보낸 뒤 입력칸을 비운다");

                panel.muteButton().fire();
                assertTrue(mine.isMuted());
                peer.sendEmoji(ChatEmoji.FIRE);
                assertEquals(0, mine.entries().stream().filter(e -> !e.mine() && e.emoji() == ChatEmoji.FIRE).count());
                now.addAndGet(ChatSession.MIN_INTERVAL_MS);
                press(screen, KeyCode.F1);
                assertEquals(ChatEmoji.THUMBS_UP, mine.entries().get(mine.entries().size() - 1).emoji(), "F1은 첫 이모티콘");
                press(screen, KeyCode.ESCAPE);
                assertFalse(channelConnected(mine), "입력 중이 아닐 때 Esc는 나가기");
            } finally {
                stage.close();
            }
        });
    }

    private static boolean channelConnected(ChatSession session) {
        return session.state() == ConnectionState.CONNECTED;
    }

    @Test
    void gameBlocksPieceKeysWhileTypingAndSendsEmojiWithFunctionKeys() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                AtomicLong now = new AtomicLong(2_000_000);
                LinkedFakeChannels link = new LinkedFakeChannels();
                ChatSession mine = new ChatSession(link.server(), now::get);
                ChatSession peer = new ChatSession(link.client(), now::get);
                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch match = new P2pMatch(mine, P2pRole.SERVER, config);
                match.install();
                P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { }, mine);
                Scene scene = new Scene(view, 960, 640);
                stage.setScene(scene);
                stage.show();
                settle(scene);
                view.requestFocus();
                ChatPanel panel = (ChatPanel) view.lookup(".chat-panel");
                assertNotNull(panel);
                assertFalse(panel.inputField().isVisible(), "평소에는 입력칸이 닫혀 있다");
                com.team10.tetris.screen.p2p.MultiChatUiTest.assertTopLayerLetsClicksThrough(view);

                int col = match.mySnapshot().currentBlock().col();
                press(view, KeyCode.LEFT);
                assertEquals(col - 1, match.mySnapshot().currentBlock().col(), "평소에는 조작 키가 먹는다");
                col = match.mySnapshot().currentBlock().col();

                press(view, KeyCode.ENTER);
                assertTrue(panel.isTyping(), "Enter로 입력 시작");
                assertTrue(panel.inputField().isVisible());
                press(panel.inputField(), KeyCode.LEFT);
                press(panel.inputField(), KeyCode.SPACE);
                assertEquals(col, match.mySnapshot().currentBlock().col(), "입력 중에는 블록이 움직이지 않는다");
                press(panel.inputField(), KeyCode.ESCAPE);
                assertFalse(panel.isTyping());
                assertFalse(panel.inputField().isVisible(), "Esc로 입력칸을 닫는다");

                press(view, KeyCode.F2);
                assertEquals(ChatEmoji.THUMBS_DOWN, peer.entries().get(peer.entries().size() - 1).emoji(), "F2는 두 번째 이모티콘");
                assertEquals(col, match.mySnapshot().currentBlock().col());

                now.addAndGet(ChatSession.MIN_INTERVAL_MS);
                press(view, KeyCode.ENTER);
                panel.inputField().setText("굿게임");
                panel.inputField().fireEvent(new javafx.event.ActionEvent());
                assertEquals("굿게임", peer.entries().get(peer.entries().size() - 1).text());
                assertFalse(panel.isTyping(), "보내면 입력칸이 닫힌다");

                peer.send(new ReadyChanged(true));
                now.addAndGet(ChatSession.MIN_INTERVAL_MS);
                peer.sendText("너도 굿게임");
                view.redraw();
                settle(scene);
                assertTrue(lines(panel).contains("상대 : 너도 굿게임"), "「이름 : 글」 모양");
                assertTrue(lines(panel).contains("나 : 굿게임"));
                var own = (javafx.scene.control.Label) panel.lookup(".chat-mine");
                var other = (javafx.scene.control.Label) panel.lookup(".chat-theirs");
                assertEquals(javafx.scene.paint.Color.web("#e0b060"), own.getTextFill());
                assertEquals(javafx.scene.paint.Color.web("#f2e6d0"), other.getTextFill());
                capture(scene, "game");
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void p2pLobbyKeepsChatVisibleAndPreservesDraftOnOrientationChange() throws Exception {
        onFx(() -> {
            LinkedFakeChannels link = new LinkedFakeChannels();
            ChatSession mine = new ChatSession(link.server());
            P2pLobbyFlow flow = new P2pLobbyFlow(mine, P2pRole.SERVER, NO_GAME);
            P2pLobbyScreen screen = new P2pLobbyScreen(flow, mine);
            Scene scene = new Scene(screen, 960, 640);
            settle(scene);

            ChatPanel wide = (ChatPanel) screen.lookup(".chat-panel");
            wide.focusInput();
            wide.inputField().setText("작성 중");

            screen.resize(640, 900);
            settle(scene);
            ChatPanel narrow = (ChatPanel) screen.lookup(".chat-panel");
            assertEquals(592.0, narrow.getWidth());
            assertEquals(128.0, narrow.getHeight());
            assertTrue(narrow.localToScene(narrow.getLayoutBounds()).getMaxY() <= 900);
            assertEquals("작성 중", narrow.inputField().getText());
            assertSame(narrow.inputField(), scene.getFocusOwner());

            narrow.inputField().setText("수정한 메시지");
            screen.resize(960, 640);
            settle(scene);
            assertEquals("수정한 메시지", wide.inputField().getText());
            assertSame(wide.inputField(), scene.getFocusOwner());
        });
    }

    @Test
    void nicknamesReplaceMeAndPeerInTheLobbyTheGameAndTheChatLines() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                AtomicLong now = new AtomicLong(3_000_000);
                LinkedFakeChannels link = new LinkedFakeChannels();
                ChatSession mine = new ChatSession(link.server(), now::get);
                ChatSession peer = new ChatSession(link.client(), now::get);
                mine.setMyNickname("정해왕");
                P2pLobbyFlow flow = new P2pLobbyFlow(mine, P2pRole.SERVER, NO_GAME);
                P2pLobbyScreen screen = new P2pLobbyScreen(flow, mine);
                Scene scene = new Scene(screen, 960, 640);
                stage.setScene(scene);
                stage.show();
                flow.start();
                settle(scene);
                assertTrue(texts(screen).contains("정해왕 (서버)"), "내 닉네임");
                assertTrue(texts(screen).contains("상대 (클라이언트)"), "상대 닉네임을 받기 전에는 「상대」");

                peer.setMyNickname("리바이");
                settle(scene);
                assertTrue(texts(screen).contains("리바이 (클라이언트)"), "상대 닉네임이 도착하면 대기실 표시가 바뀐다");
                peer.sendText("안녕");
                settle(scene);
                ChatPanel panel = (ChatPanel) screen.lookup(".chat-panel");
                assertTrue(lines(panel).contains("리바이 : 안녕"), "채팅 줄에도 닉네임");
                mine.sendText("반가워");
                settle(scene);
                assertTrue(lines(panel).contains("정해왕 : 반가워"));

                VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
                P2pMatch match = new P2pMatch(mine, P2pRole.SERVER, config);
                match.install();
                P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { }, mine);
                Scene gameScene = new Scene(view, 960, 640);
                stage.setScene(gameScene);
                settle(gameScene);
                assertTrue(texts(view).contains("정해왕 (서버)"));
                assertTrue(texts(view).contains("리바이 (클라이언트)"));
                now.addAndGet(ChatSession.MIN_INTERVAL_MS);
                peer.setMyNickname("에렌");
                view.redraw();
                assertTrue(texts(view).contains("에렌 (클라이언트)"), "게임 중 닉네임이 바뀌어도 다음 그리기에 반영");
            } finally {
                stage.close();
            }
        });
    }

    private static List<String> texts(Node root) {
        return root.lookupAll(".label").stream().map(n -> ((Label) n).getText()).toList();
    }

    @Test
    void aGameScreenStopsListeningWhenItLeavesTheWindowSoRematchesDoNotPileUpPanels() throws Exception {
        onFx(() -> {
            AtomicLong now = new AtomicLong(4_000_000);
            LinkedFakeChannels link = new LinkedFakeChannels();
            ChatSession mine = new ChatSession(link.server(), now::get);
            VersusConfig config = VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL);
            P2pMatch match = new P2pMatch(mine, P2pRole.SERVER, config);
            match.install();
            assertEquals(0, mine.updateListenerCount());
            for (int round = 0; round < 3; round++) { // 재대전마다 새 게임 화면이 만들어진다
                P2pGameView view = new P2pGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { }, mine);
                Scene scene = new Scene(view, 960, 640);
                assertEquals(1, mine.updateListenerCount(), "화면에 붙어 있는 동안 하나");
                scene.setRoot(new javafx.scene.layout.StackPane()); // 화면에서 빠진다
                assertEquals(0, mine.updateListenerCount(), "빠지면 등록을 지운다(지난 패널이 쌓이지 않는다)");
            }
        });
    }
}
