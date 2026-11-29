package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** V13 확인 창(3-3·5-3)의 키 조작: 기본 선택은 취소, ←→로 옮겨 Enter, ESC는 취소(한 버튼이면 확인). */
@Tag("ui")
class V13DialogTest {
    private static void fx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable error) { failure.set(error); } finally { done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    @Test void confirmStartsOnCancelAndOnlyAnExplicitChoiceDeletes() throws Exception {
        fx(() -> {
            int[] result = {0, 0}; // 취소 횟수, 삭제 횟수
            V13Dialog dialog = V13Dialog.confirm("점수 초기화", "계속할까요?", "취소", "삭제", () -> result[0]++, () -> result[1]++);
            assertEquals("▶ 취소", dialog.buttons().get(0).getText());
            dialog.handleKey(KeyCode.ENTER);
            assertArrayEquals(new int[] {1, 0}, result, "Enter만 눌러서는 지워지지 않는다");
            dialog.handleKey(KeyCode.ESCAPE);
            assertArrayEquals(new int[] {2, 0}, result);
            dialog.handleKey(KeyCode.RIGHT);
            assertEquals("▶ 삭제", dialog.buttons().get(1).getText());
            dialog.handleKey(KeyCode.ENTER);
            assertArrayEquals(new int[] {2, 1}, result);
            assertFalse(dialog.handleKey(KeyCode.F5), "상관없는 키는 처리하지 않는다");
            Scene scene = new Scene((javafx.scene.Parent) dialog.overlay(), 1180, 750);
            assertNotNull(scene.getRoot().lookup(".v13-modal-card"));
        });
    }

    @Test void noticeClosesWithEnterOrEscape() throws Exception {
        fx(() -> {
            int[] closed = {0};
            V13Dialog dialog = V13Dialog.notice("점수가 초기화되었습니다", "확인", "확인", () -> closed[0]++);
            dialog.handleKey(KeyCode.ENTER);
            dialog.handleKey(KeyCode.ESCAPE);
            assertEquals(2, closed[0]);
        });
    }
}
