package com.team10.tetris.screen.p2p;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.team10.tetris.multi.MultiConnector;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;

/**
 * 한글 입력기(IME)는 포커스가 옮겨 가는 순간 그 노드가 입력기 요청을 받을 준비가 됐는지로 켜진다.
 * 입력칸의 스킨이 생기기 전에 포커스를 주면 입력기가 꺼진 채 남아 자음·모음이 따로 입력된다.
 */
@Tag("ui")
class MultiNicknameImeUiTest {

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
        assertTrue(done.await(30, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    @Test
    void nicknameFieldIsReadyForInputMethodWhenItReceivesFocus() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            try {
                Scene scene = new Scene(new Pane(), 960, 640);
                stage.setScene(scene);
                stage.show();
                AtomicReference<Boolean> imeReady = new AtomicReference<>();
                scene.focusOwnerProperty().addListener((observable, before, owner) -> {
                    // JavaFX Scene이 입력기를 켜는 조건과 같다.
                    if (owner instanceof TextField) imeReady.set(owner.getInputMethodRequests() != null
                            && owner.getOnInputMethodTextChanged() != null);
                });
                // AppController.showMultiConnect와 같은 순서: 화면을 루트로 올리고 바로 기본 포커스를 준다.
                MultiConnectScreen view = new MultiConnectScreen(new MultiConnectFlow(MultiConnector.socket(), null), () -> { });
                scene.setRoot(view);
                view.focusDefault();
                Node owner = scene.getFocusOwner();
                assertInstanceOf(TextField.class, owner, "닉네임 입력칸에 포커스");
                assertEquals(Boolean.TRUE, imeReady.get(), "포커스를 받는 순간 한글 입력기를 켤 수 있어야 한다");
            } finally {
                stage.close();
            }
        });
    }
}
