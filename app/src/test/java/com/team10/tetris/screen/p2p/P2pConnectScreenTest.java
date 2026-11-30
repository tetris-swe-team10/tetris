package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.screen.p2p.P2pConnectFlow.Step;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/** P2P 접속 화면의 단계 전환과 키보드 조작. 화면 캡처는 build/ui-smoke/p2p-*.png */
@Tag("ui")
class P2pConnectScreenTest {

    private static final class FakeConnector implements P2pConnector {
        FakeConnectionChannel last;

        @Override public ConnectionChannel listen() {
            return create();
        }

        @Override public ConnectionChannel connect(String host) {
            return create();
        }

        private FakeConnectionChannel create() {
            last = new FakeConnectionChannel();
            last.changeState(ConnectionState.CONNECTING);
            return last;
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
        Path out = Path.of("build/ui-smoke/p2p-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    private static String focusedText(Scene scene) {
        return scene.getFocusOwner() instanceof Button button ? button.getText() : String.valueOf(scene.getFocusOwner());
    }

    private static void settle(Scene scene) {
        for (int i = 0; i < 3; i++) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    @Test
    void layoutIsCenteredAndScalesWithWindowSize() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                double baseTitle = -1;
                for (int[] size : new int[][] {{960, 640}, {1920, 1080}, {1280, 720}, {640, 480}, {640, 900}}) {
                    Stage stage = new Stage();
                    try {
                        FakeConnector connector = new FakeConnector();
                        P2pConnectFlow flow = new P2pConnectFlow(connector);
                        P2pConnectScreen screen = new P2pConnectScreen(flow, () -> { });
                        Scene scene = new Scene(screen, size[0], size[1]);
                        stage.setScene(scene);
                        stage.show();
                        settle(scene);
                        assertTrue(screen.lookupAll(".button").stream()
                                .filter(Button.class::isInstance).map(Button.class::cast)
                                .noneMatch(button -> button.getText().contains("전용 서버")));
                        String name = size[0] + "x" + size[1];

                        assertTrue(screen.lookupAll(".scroll-pane").isEmpty(), name + " 스크롤 없음");
                        for (Node button : screen.lookupAll(".button")) {
                            var b = button.localToScene(button.getBoundsInLocal());
                            assertTrue(b.getMinX() >= 0 && b.getMaxX() <= size[0], name + " 버튼 가로 범위");
                            assertTrue(b.getMinY() >= 0 && b.getMaxY() <= size[1], name + " 버튼 세로 범위");
                        }
                        capture(scene, "choose-" + name);

                        flow.openServer();
                        settle(scene);
                        capture(scene, "hosting-" + name);
                    } finally {
                        stage.close();
                    }
                }
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test
    void portraitWindowStacksTheChoiceCardsAndTheClientPanels() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            Stage stage = new Stage();
            try {
                P2pConnectFlow flow = new P2pConnectFlow(new FakeConnector());
                P2pConnectScreen screen = new P2pConnectScreen(flow, () -> { });
                Scene scene = new Scene(screen, 640, 900);
                stage.setScene(scene);
                stage.show();
                settle(scene);
                var cards = new java.util.ArrayList<>(screen.lookupAll(".p2p-card"));
                assertEquals(2, cards.size());
                var first = cards.get(0).localToScene(cards.get(0).getLayoutBounds());
                var second = cards.get(1).localToScene(cards.get(1).getLayoutBounds());
                assertTrue(second.getMinY() >= first.getMaxY(), "세로 창에서는 서버·클라이언트 카드가 위아래로 쌓인다");
                double scale = Math.min(scene.getWidth() / 640, scene.getHeight() / 900);
                assertEquals(592 * scale, first.getWidth(), 2, "작업 영역에 맞춰 축소된 세로 카드 너비");

                flow.chooseClient();
                settle(scene);
                var panels = new java.util.ArrayList<>(screen.lookupAll(".p2p-card"));
                assertEquals(2, panels.size(), "접속 입력 판과 연결 상태 판");
                var input = panels.get(0).localToScene(panels.get(0).getLayoutBounds());
                var status = panels.get(1).localToScene(panels.get(1).getLayoutBounds());
                assertTrue(status.getMinY() >= input.getMaxY(), "연결 상태 판이 입력 판 아래에 있다");
                capture(scene, "client-640x900");
                ((TextField) screen.lookup(".text-field")).setText("192.168.");
                for (int[] dimensions : new int[][] {{960, 640}, {640, 900}}) {
                    screen.resize(dimensions[0], dimensions[1]);
                    screen.applyCss(); screen.layout();
                    assertEquals("192.168.", ((TextField) screen.lookup(".text-field")).getText(),
                            "가로·세로 전환에도 미완성 IP 초안을 유지한다");
                }
                assertEquals(Step.CLIENT_INPUT, flow.step(), "리사이즈는 접속을 시도하지 않는다");
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                stage.close();
                done.countDown();
            }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test
    void keyboardWalksThroughConnectScreens() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            Stage stage = new Stage();
            try {
                FakeConnector connector = new FakeConnector();
                P2pConnectFlow flow = new P2pConnectFlow(connector);
                AtomicInteger exits = new AtomicInteger();
                P2pConnectScreen screen = new P2pConnectScreen(flow, exits::incrementAndGet);
                Scene scene = new Scene(screen, 960, 640);
                stage.setScene(scene);
                stage.show();
                screen.focusDefault();
                screen.applyCss();
                screen.layout();

                assertEquals(Step.CHOOSE, screen.step());
                assertEquals("서버 열기", focusedText(scene));
                capture(scene, "choose");

                press(scene, KeyCode.RIGHT);
                assertEquals("접속하기", focusedText(scene));
                press(scene, KeyCode.ENTER);
                assertEquals(Step.CLIENT_INPUT, screen.step());
                TextField field = assertInstanceOf(TextField.class, scene.getFocusOwner());

                field.setText("192.168.0.999");
                field.fireEvent(new ActionEvent());
                assertEquals(Step.CLIENT_INPUT, screen.step());
                assertTrue(screen.lookupAll(".p2p-notice").stream()
                        .anyMatch(node -> ((Label) node).getText().equals(P2pConnectFlow.INVALID_ADDRESS)));
                capture(scene, "client-error");

                TextField retry = (TextField) scene.getFocusOwner();
                retry.setText("192.168.0.12");
                retry.fireEvent(new ActionEvent());
                assertEquals(Step.CONNECTING, screen.step());
                capture(scene, "client-connecting");

                press(scene, KeyCode.ESCAPE);
                assertEquals(Step.CLIENT_INPUT, screen.step());
                press(scene, KeyCode.ESCAPE);
                assertEquals(Step.CHOOSE, screen.step());

                press(scene, KeyCode.ENTER);
                assertEquals(Step.HOSTING, screen.step());
                assertFalse(screen.lookupAll(".p2p-ip").isEmpty());
                screen.applyCss();
                screen.layout();
                capture(scene, "hosting");

                connector.last.changeState(ConnectionState.CONNECTED);
                assertEquals(Step.CONNECTED, screen.step());
                screen.applyCss();
                screen.layout();
                capture(scene, "connected");
                assertEquals("연결 끊기", focusedText(scene));

                press(scene, KeyCode.ENTER);
                assertEquals(Step.CHOOSE, screen.step());
                assertEquals(ConnectionState.DISCONNECTED, connector.last.state());

                press(scene, KeyCode.ESCAPE);
                assertEquals(1, exits.get());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                stage.close();
                done.countDown();
            }
        });
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
