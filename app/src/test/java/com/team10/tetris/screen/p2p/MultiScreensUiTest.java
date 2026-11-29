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

import com.team10.tetris.game.Board;
import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.multi.MultiConnector;
import com.team10.tetris.multi.MultiGameLauncher;
import com.team10.tetris.multi.MultiGameView;
import com.team10.tetris.multi.MultiLobbyFlow;
import com.team10.tetris.multi.MultiMatch;
import com.team10.tetris.multi.MultiProtocol.AttackRouted;
import com.team10.tetris.multi.MultiProtocol.MatchEnd;
import com.team10.tetris.multi.MultiProtocol.MatchStart;
import com.team10.tetris.multi.MultiProtocol.PlayerBoard;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.PlayerOut;
import com.team10.tetris.multi.MultiProtocol.Roster;
import com.team10.tetris.multi.MultiProtocol.Standing;
import com.team10.tetris.multi.MultiServer;
import com.team10.tetris.multi.MultiProtocol;
import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.ui.CanvasBoardRenderer;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

/** 다인 대전 화면: 첫 화면·대기실·게임·결과가 여러 창 크기에서 화면 안에 그려지는지. 캡처는 build/ui-smoke/multi-*.png */
@Tag("ui")
class MultiScreensUiTest {

    private static final int[][] SIZES = {{960, 640}, {640, 900}, {1920, 1080}};

    private static void onFx(ThrowingRunnable body) throws Exception {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException ready) {
            // 이미 시작됨
        }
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

    private static List<String> labelTexts(Node root) {
        return root.lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
    }

    /** 각 창 크기에서 보이는 버튼이 모두 창 안에 있는지 확인하고 캡처한다. */
    private static void checkSizes(Parent view, String name) throws IOException {
        for (int[] size : SIZES) {
            Stage stage = new Stage();
            Scene scene = new Scene(view, size[0], size[1]);
            stage.setScene(scene);
            for (int i = 0; i < 3; i++) {
                view.applyCss();
                view.layout();
            }
            for (Node node : view.lookupAll(".button")) {
                if (!node.isVisible() || node.getScene() == null) continue;
                var bounds = node.localToScene(node.getBoundsInLocal());
                assertTrue(bounds.getMinX() >= -1 && bounds.getMaxX() <= size[0] + 1, name + " 버튼 가로 " + bounds);
                assertTrue(bounds.getMinY() >= -1 && bounds.getMaxY() <= size[1] + 1, name + " 버튼 세로 " + bounds);
            }
            WritableImage image = scene.snapshot(null);
            BufferedImage png = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < size[1]; y++) {
                for (int x = 0; x < size[0]; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            }
            Path out = Path.of("build/ui-smoke/multi-" + name + "-" + size[0] + "x" + size[1] + ".png");
            Files.createDirectories(out.getParent());
            ImageIO.write(png, "png", out.toFile());
            scene.setRoot(new javafx.scene.layout.Pane());
            stage.close();
        }
    }

    private static final MultiConnector NO_NETWORK = new MultiConnector() {
        @Override
        public MultiServer openServer() throws IOException {
            throw new IOException("테스트");
        }

        @Override
        public ConnectionChannel connect(String host, int port) {
            return new FakeConnectionChannel();
        }

        @Override
        public int port() {
            return 52011;
        }
    };

    private static final MultiGameLauncher NO_GAME = (channel, myId, start, exit) -> { };

    private static List<PlayerInfo> roster(boolean returning) {
        return List.of(new PlayerInfo(1, "방장", true, false, true),
                new PlayerInfo(2, "가나다", false, true, true),
                new PlayerInfo(3, "라마", false, false, !returning));
    }

    @Test
    void joinButtonKeepsAGapBelowThreeRecentHosts() throws Exception {
        java.nio.file.Path file = java.nio.file.Files.createTempFile("recent-hosts", ".txt");
        try {
            RecentHosts recent = new RecentHosts(file);
            recent.remember("192.168.0.11");
            recent.remember("192.168.0.12");
            recent.remember("192.168.0.13");
            onFx(() -> {
                MultiConnectFlow flow = new MultiConnectFlow(NO_NETWORK, recent);
                MultiConnectScreen view = new MultiConnectScreen(flow, () -> { });
                flow.chooseJoin("손님");
                new Scene(view, 960, 640);
                view.applyCss();
                view.layout();
                Button join = view.lookupAll(".button").stream().filter(node -> node instanceof Button b && "들어가기".equals(b.getText()))
                        .map(Button.class::cast).findFirst().orElseThrow();
                double lastRecentBottom = view.lookupAll(".recent").stream()
                        .mapToDouble(node -> node.getBoundsInParent().getMaxY()).max().orElseThrow();
                assertTrue(join.getBoundsInParent().getMinY() - lastRecentBottom >= 10,
                        "최근 접속 마지막 행과 들어가기 버튼 사이 간격: " + (join.getBoundsInParent().getMinY() - lastRecentBottom));
            });
        } finally {
            java.nio.file.Files.deleteIfExists(file);
        }
    }

    @Test
    void connectScreenShowsNicknameAndBothChoices() throws Exception {
        onFx(() -> {
            MultiConnectFlow flow = new MultiConnectFlow(NO_NETWORK, null);
            MultiConnectScreen view = new MultiConnectScreen(flow, () -> { });
            List<String> texts = labelTexts(view);
            assertTrue(texts.contains("다인 대전"));
            assertTrue(texts.contains("닉네임"));
            checkSizes(view, "connect");
            flow.createRoom("방장");
            assertTrue(flow.notice().contains("방을 만들 수 없습니다"), "포트를 열지 못하면 안내");
            flow.chooseJoin("손님");
            assertEquals(MultiConnectFlow.Step.JOIN_INPUT, view.step());
            assertTrue(labelTexts(view).contains("방장 IP"));
            checkSizes(view, "join");
        });
    }

    @Test
    void p2pFirstScreenHasMultiVersusEntry() throws Exception {
        onFx(() -> {
            P2pConnectScreen view = new P2pConnectScreen(new P2pConnectFlow(P2pConnector.socket(0, Runnable::run)), () -> { });
            assertTrue(view.lookupAll(".button").stream().noneMatch(node -> ((Button) node).getText().startsWith("다인 대전")),
                    "입구를 연결하지 않으면 1:1 화면 그대로");
            boolean[] opened = {false};
            view.setOnMultiVersus(() -> opened[0] = true);
            Button entry = view.lookupAll(".button").stream().map(Button.class::cast)
                    .filter(button -> button.getText().startsWith("다인 대전")).findFirst().orElseThrow();
            entry.fire();
            assertTrue(opened[0]);
            checkSizes(view, "p2p-entry");
        });
    }

    @Test
    void lobbyShowsPlayersAndHostStartRule() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            MultiLobbyFlow host = new MultiLobbyFlow(channel, 1, null, NO_GAME);
            MultiLobbyScreen view = new MultiLobbyScreen(host);
            host.start();
            channel.receiveFromPeer(new Roster(roster(true), VersusConfig.of(VersusRule.ITEM, Difficulty.HARD), false));
            List<String> texts = labelTexts(view);
            assertTrue(texts.contains("방장 (나)"), texts.toString());
            assertTrue(texts.contains("돌아오는 중"));
            assertTrue(texts.contains("빈 자리"));
            assertTrue(texts.contains("참가자 3/4"));
            assertFalse(host.canStart(), "돌아오는 중인 사람이 있으면 시작 불가");
            assertTrue(view.lookupAll(".button").stream().anyMatch(node -> "모두 준비하면 시작".equals(((Button) node).getText())));
            channel.receiveFromPeer(new Roster(roster(false).subList(0, 2), VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), false));
            assertTrue(view.lookupAll(".button").stream().anyMatch(node ->
                    (MultiProtocol.MIN_PLAYERS + "명 이상 모이면 시작").equals(((Button) node).getText())));
            channel.receiveFromPeer(new Roster(roster(true), VersusConfig.of(VersusRule.ITEM, Difficulty.HARD), false));
            checkSizes(view, "lobby-host");

            FakeConnectionChannel guestChannel = new FakeConnectionChannel();
            MultiLobbyFlow guest = new MultiLobbyFlow(guestChannel, 2, null, NO_GAME);
            MultiLobbyScreen guestView = new MultiLobbyScreen(guest);
            guest.start();
            guestChannel.receiveFromPeer(new Roster(roster(false), VersusConfig.of(VersusRule.TIME_LIMIT, Difficulty.EASY), false));
            assertTrue(labelTexts(guestView).contains("시간제한 120초 · Easy"));
            assertTrue(guestView.lookupAll(".button").stream()
                    .anyMatch(node -> "준비 취소".equals(((Button) node).getText())));
            checkSizes(guestView, "lobby-guest");
        });
    }

    @Test
    void gameShowsOpponentsAttacksAndStandings() throws Exception {
        onFx(() -> {
            FakeConnectionChannel channel = new FakeConnectionChannel();
            List<PlayerInfo> players = List.of(new PlayerInfo(1, "방장", true, false, false),
                    new PlayerInfo(2, "가나다", false, false, false), new PlayerInfo(3, "라마", false, false, false),
                    new PlayerInfo(4, "바사아자차카", false, false, false));
            MultiMatch match = new MultiMatch(channel, 1,
                    new MatchStart(VersusConfig.of(VersusRule.NORMAL, Difficulty.NORMAL), players));
            match.install();
            MultiGameView view = new MultiGameView(match, new CanvasBoardRenderer(), GameKeyBindings.defaults(), () -> { }, () -> { });
            GameEngine other = new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL));
            List<Boolean> row = new java.util.ArrayList<>(java.util.Collections.nCopies(Board.WIDTH, true));
            row.set(3, false);
            other.receiveAttack(new AttackLines(List.of(row, row, row)));
            channel.receiveFromPeer(new PlayerBoard(2, 0, other.snapshot()));
            channel.receiveFromPeer(new AttackRouted(1, 2, 3));
            channel.receiveFromPeer(new AttackRouted(3, 1, 2));
            channel.receiveFromPeer(new PlayerOut(4, 4, false));
            view.redraw();
            List<String> texts = labelTexts(view);
            assertTrue(texts.contains("대기 공격 3줄"), texts.toString());
            assertTrue(texts.contains("▶ 공격 +3"));
            assertTrue(texts.contains("탈락\n4위"));
            assertTrue(texts.contains("나 → 가나다  3줄"));
            assertTrue(texts.contains("받은 공격\n라마 +2줄"));
            checkSizes(view, "game");

            channel.receiveFromPeer(new MatchEnd(List.of(new Standing(2, "가나다", 1, 900),
                    new Standing(1, "방장", 2, 700), new Standing(3, "라마", 3, 300), new Standing(4, "바사아자차카", 4, 100))));
            assertTrue(labelTexts(view).contains("2위"));
            assertTrue(view.lookupAll(".button").stream().anyMatch(node -> "▶ 대기실로".equals(((Button) node).getText())));
            checkSizes(view, "result");
        });
    }
}
