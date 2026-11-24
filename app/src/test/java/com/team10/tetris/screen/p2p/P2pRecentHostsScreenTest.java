package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.team10.tetris.net.ConnectionChannel;
import com.team10.tetris.net.ConnectionState;
import com.team10.tetris.net.FakeConnectionChannel;
import com.team10.tetris.screen.p2p.P2pConnectFlow.Step;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;

/** 클라이언트 접속 화면의 최근 접속 목록 (P-8). 캡처는 build/ui-smoke/p2p-recent-*.png */
@Tag("ui")
class P2pRecentHostsScreenTest {

    @TempDir
    Path dir;

    private static void press(Scene scene, KeyCode code) {
        Node target = scene.getFocusOwner() == null ? scene.getRoot() : scene.getFocusOwner();
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void settle(Scene scene) {
        for (int i = 0; i < 3; i++) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    private static void capture(Scene scene, String name) throws Exception {
        WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        BufferedImage png = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build/ui-smoke/p2p-recent-" + name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }

    @Test
    void recentHostsArePrefilledListedAndSelectableByKeyboard() throws Exception {
        RecentHosts store = new RecentHosts(dir.resolve("p2p-recent-hosts.txt"));
        store.remember("192.168.0.7");
        store.remember("192.168.35.20");
        List<String> connected = new ArrayList<>();
        P2pConnector connector = new P2pConnector() {
            @Override public ConnectionChannel listen() {
                return new FakeConnectionChannel();
            }
            @Override public ConnectionChannel connect(String host) {
                connected.add(host);
                FakeConnectionChannel channel = new FakeConnectionChannel();
                channel.changeState(ConnectionState.CONNECTING);
                return channel;
            }
        };

        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                for (int[] size : new int[][] {{960, 640}, {640, 480}}) {
                    Stage stage = new Stage();
                    try {
                        connected.clear();
                        P2pConnectFlow flow = new P2pConnectFlow(connector, store);
                        P2pConnectScreen screen = new P2pConnectScreen(flow, () -> { });
                        Scene scene = new Scene(screen, size[0], size[1]);
                        stage.setScene(scene);
                        stage.show();
                        flow.chooseClient();
                        settle(scene);
                        String name = size[0] + "x" + size[1];

                        TextField field = assertInstanceOf(TextField.class, scene.getFocusOwner(), name);
                        assertEquals("192.168.35.20", field.getText(), "가장 최근 주소를 미리 채움");
                        List<String> chips = screen.lookupAll(".p2p-chip").stream()
                                .map(node -> ((Button) node).getText()).toList();
                        assertEquals(List.of("192.168.35.20", "192.168.0.7"), chips);
                        for (Node chip : screen.lookupAll(".p2p-chip")) {
                            var b = chip.localToScene(chip.getBoundsInLocal());
                            assertTrue(b.getMinX() >= 0 && b.getMaxX() <= size[0], name + " 버튼 가로 범위");
                        }
                        capture(scene, name);

                        // 입력칸에서 ↓ → 첫 최근 주소 → → 다음 주소 → Enter로 접속
                        press(scene, KeyCode.DOWN);
                        press(scene, KeyCode.RIGHT);
                        assertEquals("192.168.0.7", ((Button) scene.getFocusOwner()).getText());
                        press(scene, KeyCode.ENTER);
                        assertEquals(Step.CONNECTING, flow.step());
                        assertEquals(List.of("192.168.0.7"), connected);
                        assertTrue(screen.lookupAll(".p2p-chip").isEmpty(), "접속 중에는 목록 숨김");
                    } finally {
                        stage.close();
                    }
                }

                Stage stage = new Stage();
                try {
                    P2pConnectFlow empty = new P2pConnectFlow(connector, new RecentHosts(dir.resolve("none.txt")));
                    P2pConnectScreen screen = new P2pConnectScreen(empty, () -> { });
                    stage.setScene(new Scene(screen, 960, 640));
                    stage.show();
                    empty.chooseClient();
                    assertTrue(screen.lookupAll(".p2p-chip").isEmpty(), "처음 실행이면 목록 없음");
                    assertEquals("", ((TextField) screen.lookup(".p2p-input")).getText());
                } finally {
                    stage.close();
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
}
