package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.input.VersusKeyBindings;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 2인 키 설정 창: 키 바꾸기, 겹치는 키 막기, 저장/닫기, ESC 동작. */
@Tag("ui")
class VersusKeyDialogUiTest {
    @TempDir Path temp;

    private static final KeyCode FREE_KEY = KeyCode.G;

    private static Parent dialogRoot() {
        return Window.getWindows().stream().filter(Window::isShowing).map(w -> w.getScene().getRoot())
                .filter(root -> root.getStyleClass().contains("keys-root")).findFirst().orElseThrow();
    }

    private static List<Button> changeButtons(Parent root) {
        return root.lookupAll(".keys-button").stream().map(n -> (Button) n).filter(b -> b.getText().equals("변경")).toList();
    }

    private static List<String> caps(Parent root) {
        return root.lookupAll(".label").stream().map(n -> (Label) n)
                .filter(l -> l.getStyleClass().contains("keys-cap") || l.getStyleClass().contains("keys-cap-waiting"))
                .map(Label::getText).toList();
    }

    private static Button named(Parent root, String text) {
        return root.lookupAll(".keys-button").stream().map(n -> (Button) n).filter(b -> b.getText().contains(text)).findFirst().orElseThrow();
    }

    private static void press(Parent root, KeyCode code) {
        root.getScene().getRoot().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static Node error(Parent root) {
        return root.lookup(".keys-error-box");
    }

    /** 창을 띄우고(모달이라 대기), 띄워진 뒤 {@code drive}가 조작한다. */
    private Optional<VersusKeyBindings> run(VersusKeyBindings current, Path file, java.util.function.Consumer<Parent> drive) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        AtomicReference<Optional<VersusKeyBindings>> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            Stage owner = new Stage();
            try {
                owner.setScene(new Scene(new StackPane(), 960, 640));
                owner.show();
                Platform.runLater(() -> {
                    try { drive.accept(dialogRoot()); } catch (Throwable t) { failure.set(t); Window.getWindows().forEach(w -> { if (w != owner) w.hide(); }); }
                });
                result.set(VersusKeyDialog.show(owner, current, file));
            } catch (Throwable t) { failure.set(t); } finally { owner.close(); done.countDown(); }
        });
        assertTrue(done.await(40, TimeUnit.SECONDS), "창이 닫히지 않음");
        if (failure.get() != null) throw new AssertionError(failure.get());
        return result.get();
    }

    @Test
    void changingAKeyShowsItAndSavingWritesTheFileAndReturnsTheNewKeys() throws Exception {
        VersusKeyBindings defaults = VersusKeyBindings.defaults();
        Path file = temp.resolve("versus-keys.properties");
        Optional<VersusKeyBindings> saved = run(defaults, file, root -> {
            assertEquals(12, changeButtons(root).size(), "두 플레이어 × 6개 조작");
            List<String> before = caps(root);
            changeButtons(root).get(0).fire(); // 1P 왼쪽
            assertTrue(caps(root).contains("키 입력…"), "키를 기다리는 표시");
            press(root, FREE_KEY);
            assertFalse(caps(root).contains("키 입력…"));
            assertNotEquals(before.get(0), caps(root).get(0), "1P 왼쪽 키가 바뀐 모양");
            assertFalse(error(root).isVisible());
            named(root, "저장").fire();
        });
        assertTrue(saved.isPresent(), "저장하면 새 키를 돌려준다");
        assertEquals(FREE_KEY, saved.get().keyFor(new VersusKeyBindings.Input(PlayerSide.PLAYER1, GameCommand.LEFT)));
        assertEquals(defaults.keyFor(new VersusKeyBindings.Input(PlayerSide.PLAYER2, GameCommand.LEFT)),
                saved.get().keyFor(new VersusKeyBindings.Input(PlayerSide.PLAYER2, GameCommand.LEFT)), "다른 키는 그대로");
        assertTrue(Files.exists(file), "파일에 저장");
        VersusKeyBindings reloaded = VersusKeyBindings.load(file);
        for (PlayerSide side : PlayerSide.values())
            for (GameCommand command : GameCommand.values()) {
                var input = new VersusKeyBindings.Input(side, command);
                if (saved.get().keyFor(input) != null) assertEquals(saved.get().keyFor(input), reloaded.keyFor(input), "다음 실행에 같은 키: " + input);
            }
    }

    @Test
    void aKeyAlreadyUsedByThePlayerOrTheOtherPlayerIsRefusedAndNothingIsSaved() throws Exception {
        VersusKeyBindings defaults = VersusKeyBindings.defaults();
        Path file = temp.resolve("conflict.properties");
        KeyCode p1Left = defaults.keyFor(new VersusKeyBindings.Input(PlayerSide.PLAYER1, GameCommand.LEFT));
        KeyCode p2Left = defaults.keyFor(new VersusKeyBindings.Input(PlayerSide.PLAYER2, GameCommand.LEFT));
        Optional<VersusKeyBindings> result = run(defaults, file, root -> {
            List<String> before = caps(root);
            changeButtons(root).get(2).fire(); // 1P 오른쪽(row 1, P1)
            press(root, p1Left); // 1P가 이미 쓰는 키
            assertTrue(error(root).isVisible(), "같은 플레이어 안에서 겹치면 막는다");
            changeButtons(root).get(2).fire();
            press(root, p2Left); // 2P가 쓰는 키
            assertTrue(error(root).isVisible(), "상대 플레이어와 겹쳐도 막는다");
            assertTrue(caps(root).contains("키 입력…"), "막은 뒤에도 다른 키를 다시 누를 수 있게 기다린다");
            press(root, KeyCode.ESCAPE); // 키 입력 취소
            assertEquals(before, caps(root), "막으면 표시된 키가 그대로");
            named(root, "닫기").fire();
        });
        assertTrue(result.isEmpty(), "닫기만 하면 새 키가 없다");
        assertFalse(Files.exists(file), "저장하지 않았으니 파일도 없다");
    }

    @Test
    void escapeCancelsWaitingFirstAndThenClosesTheDialog() throws Exception {
        Optional<VersusKeyBindings> result = run(VersusKeyBindings.defaults(), temp.resolve("esc.properties"), root -> {
            changeButtons(root).get(1).fire();
            assertTrue(caps(root).contains("키 입력…"));
            press(root, KeyCode.ESCAPE);
            assertFalse(caps(root).contains("키 입력…"), "첫 ESC는 키 입력만 취소");
            assertTrue(root.getScene().getWindow().isShowing(), "창은 아직 열려 있다");
            press(root, KeyCode.ESCAPE); // 두 번째 ESC는 창을 닫는다
        });
        assertTrue(result.isEmpty());
    }
}
