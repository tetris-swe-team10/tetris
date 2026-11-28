package com.team10.tetris.server;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.multi.MultiGameView;

@Tag("ui") @Timeout(60)
class OnlineHubScreenTest {
    @TempDir Path dir;
    private static <T> T fx(Callable<T> body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException ready) { }
        FutureTask<T> task = new FutureTask<>(body); Platform.runLater(task); return task.get(15, TimeUnit.SECONDS);
    }
    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().filter(n -> n instanceof Button b && b.getText().equals(text))
                .map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("Missing button " + text));
    }
    private static void waitFx(Callable<Boolean> predicate) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!fx(predicate)) { if (System.nanoTime() > until) fail("UI event timed out"); Thread.sleep(20); }
    }

    @Test void twoHubsConnectJoinPlayAndVoteForAnotherRound() throws Exception {
        try (var server = DedicatedServer.open(0, dir.resolve("accounts.bin"))) {
            Scene[] scenes = new Scene[2]; OnlineHubScreen[] hubs = new OnlineHubScreen[2];
            try {
                fx(() -> {
                    for (int i = 0; i < 2; i++) {
                        int player = i;
                        hubs[i] = new OnlineHubScreen(root -> scenes[player].setRoot(root), () -> {}, GameKeyBindings.defaults(), false,
                                new GuestCredentials(dir.resolve("client-" + i + ".properties")));
                        scenes[i] = new Scene(hubs[i], 960, 640); hubs[i].applyCss(); hubs[i].layout();
                        ((TextField) hubs[i].lookup("#online-port")).setText(Integer.toString(server.port()));
                        ((TextField) hubs[i].lookup("#online-nickname")).setText("user" + i);
                        button(hubs[i], "접속").fire();
                    }
                    return null;
                });
                waitFx(() -> ((Label) hubs[0].lookup("#online-account")).getText().contains("user0")
                        && ((Label) hubs[1].lookup("#online-account")).getText().contains("user1"));
                fx(() -> { button(hubs[0], "방 만들기").fire(); return null; });
                waitFx(() -> !((TextField) hubs[0].lookup("#online-room-code")).getText().isEmpty());
                fx(() -> {
                    ((TextField) hubs[1].lookup("#online-room-code")).setText(((TextField) hubs[0].lookup("#online-room-code")).getText());
                    button(hubs[1], "코드로 입장").fire(); return null;
                });
                waitFx(() -> !button(hubs[1], "준비").isDisabled());
                fx(() -> { button(hubs[1], "준비").fire(); return null; });
                waitFx(() -> ((Label) hubs[0].lookup("#online-roster")).getText().contains("(준비)"));
                fx(() -> { button(hubs[0], "시작").fire(); return null; });
                waitFx(() -> scenes[0].getRoot() instanceof MultiGameView && scenes[1].getRoot() instanceof MultiGameView);
                for (int i = 0; i < 100; i++) {
                    boolean done = fx(() -> scenes[0].getRoot().lookupAll(".button").stream()
                            .anyMatch(n -> n instanceof Button b && b.getText().equals("▶ 재대전 동의")));
                    if (done) break;
                    fx(() -> {
                        var root = scenes[0].getRoot();
                        root.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false));
                        root.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.SPACE, false, false, false, false));
                        return null;
                    });
                    Thread.sleep(35);
                }
                Parent[] old = fx(() -> new Parent[]{scenes[0].getRoot(), scenes[1].getRoot()});
                waitFx(() -> old[0].lookupAll(".button").stream().anyMatch(n -> n instanceof Button b && b.getText().equals("▶ 재대전 동의")));
                fx(() -> { button(old[0], "▶ 재대전 동의").fire(); return null; });
                waitFx(() -> scenes[0].getRoot() == hubs[0]);
                assertSame(old[1], fx(() -> scenes[1].getRoot()), "One player's vote must not restart the game");
                fx(() -> { button(old[1], "▶ 재대전 동의").fire(); return null; });
                waitFx(() -> scenes[0].getRoot() instanceof MultiGameView && scenes[0].getRoot() != old[0]
                        && scenes[1].getRoot() instanceof MultiGameView && scenes[1].getRoot() != old[1]);
            } finally {
                fx(() -> {
                    for (int i = 0; i < 2; i++) {
                        if (hubs[i] != null) button(hubs[i], "연결 종료").fire();
                        if (scenes[i] != null) scenes[i].setRoot(new Pane());
                    }
                    return null;
                });
            }
        }
    }
}
