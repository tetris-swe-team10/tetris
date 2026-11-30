package com.team10.tetris.ui;

import com.team10.tetris.App;
import com.team10.tetris.game.*;
import com.team10.tetris.score.ScoreboardManager;
import com.team10.tetris.screen.StartScreen;
import com.team10.tetris.screen.ModeSelectionScreen;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

/** JavaFX 실제 Scene의 선택·표시·기록 흐름을 검증한다. 결과 PNG는 build/ui-smoke에 저장. */
@Tag("ui")
class GameFlowTest {
    @TempDir Path temp;
    @BeforeAll static void startJavaFx() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); started.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(started::countDown);
        }
        assertTrue(started.await(15, TimeUnit.SECONDS));
    }
    private interface FxTask { void run() throws Exception; }
    private void onFx(FxTask task) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { task.run(); } catch (Throwable e) { failure.set(e); } finally { done.countDown(); }
        });
        assertTrue(done.await(25, TimeUnit.SECONDS), "JavaFX task timed out");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
    private Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().filter(n -> n instanceof Button b && b.getText().replaceFirst("^▶ ", "").equals(text))
                .map(n -> (Button)n).findFirst().orElseThrow();
    }
    private void capture(Scene scene, String name) throws Exception {
        scene.getRoot().applyCss(); scene.getRoot().layout();
        WritableImage image = scene.snapshot(null);
        BufferedImage png = new BufferedImage((int)image.getWidth(), (int)image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < png.getHeight(); y++)
            for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Path out = Path.of("build", "ui-smoke", name + ".png");
        Files.createDirectories(out.getParent());
        ImageIO.write(png, "png", out.toFile());
    }
    private int boardPixel(javafx.scene.canvas.Canvas canvas, int row, int col) {
        // 반응형 확대/축소가 적용된 캔버스 이미지에서도 같은 보드 칸을 확인한다.
        WritableImage image = canvas.snapshot(null, null);
        int x = (int) ((col + 0.5) * image.getWidth() / Board.WIDTH);
        int y = (int) ((row + 0.5) * image.getHeight() / Board.HEIGHT);
        return image.getPixelReader().getArgb(x, y);
    }
    private void chooseDialog(Difficulty difficulty, boolean cancel, AtomicReference<Throwable> failure) {
        Platform.runLater(() -> {
            DialogPane pane = null;
            try {
                pane = Window.getWindows().stream().filter(Window::isShowing)
                        .map(w -> w.getScene().getRoot()).filter(r -> r instanceof DialogPane)
                        .map(r -> (DialogPane)r).findFirst().orElseThrow();
                if (!cancel) {
                    @SuppressWarnings("unchecked")
                    ComboBox<Difficulty> choice = (ComboBox<Difficulty>)pane.lookup(".combo-box");
                    choice.setValue(difficulty);
                }
                capture(pane.getScene(), cancel ? "difficulty-cancel" : "difficulty-hard");
                ((Button)pane.lookupButton(cancel ? ButtonType.CANCEL : ButtonType.OK)).fire();
            } catch (Throwable e) {
                failure.set(e);
                if (pane != null) ((Button)pane.lookupButton(ButtonType.CANCEL)).fire();
            }
        });
    }

    @Test void startMenuLeadsToModeScreenWhereDifficultyIsChosenBeforeStarting() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            // 실제 App은 사용자 홈의 설정·기록 파일을 쓴다. 테스트가 사용자 파일을 바꾸지 않고, 저장된 난이도에 영향받지 않게 임시 폴더를 쓴다.
            String realHome = System.getProperty("user.home");
            System.setProperty("user.home", temp.toString());
            try {
                new App().start(stage);
                stage.getScene().getRoot().applyCss();
                button(stage.getScene().getRoot(), "게임 시작").fire();
                ModeSelectionScreen modes = assertInstanceOf(ModeSelectionScreen.class, stage.getScene().getRoot());
                capture(stage.getScene(), "mode-selection");
                modes.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                assertEquals(Difficulty.HARD, modes.selectedDifficulty());
                button(stage.getScene().getRoot(), "아이템 모드 시작").fire();
                GameView view = assertInstanceOf(GameView.class, stage.getScene().getRoot());
                assertEquals(GameMode.ITEM, view.getEngine().getConfig().mode());
                assertEquals(Difficulty.HARD, view.getEngine().getConfig().difficulty());
                assertEquals(0, view.getScore());
                assertTrue(view.lookupAll(".combo-box").isEmpty(), "No in-game difficulty editing");
                view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                assertEquals(1, view.getScore());
                capture(stage.getScene(), "game-hard");
                stage.getScene().setRoot(new javafx.scene.layout.Pane()); // stop Timeline
                assertTrue(java.nio.file.Files.readString(temp.resolve(".team10-tetris").resolve("settings.properties"))
                        .contains("difficulty=HARD"), "고른 난이도가 설정 파일에 저장돼야 함");
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            } finally {
                System.setProperty("user.home", realHome);
                stage.close();
            }
        });
    }

    @Test void clearRowsAreVisibleAndResultSavesTheSameHardScore() throws Exception {
        onFx(() -> {
            Board board = new Board();
            for (int col = 0; col < Board.WIDTH; col++) if (col < 3 || col > 6) board.setCell(19, col, 1);
            GameConfig config = new GameConfig(GameMode.NORMAL, Difficulty.HARD);
            GameEngine engine = new GameEngine(board, new Tetromino(TetrominoType.I, 19, 3), config,
                    () -> new Tetromino(TetrominoType.O, 0, 3), new StandardScoringPolicy());
            GameView view = new GameView(engine);
            Stage stage = new Stage();
            Scene scene = new Scene(view, 960, 640);
            stage.setScene(scene); stage.show();
            try {
                engine.moveDown(); view.redraw();
                assertEquals(GameState.CLEARING, engine.getState());
                assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label)n).getText().equals("LINE CLEAR")));
                capture(scene, "line-clear");
                AtomicReference<Throwable> resultFailure = new AtomicReference<>();
                Platform.runLater(() -> {
                    try {
                        assertEquals(GameState.PAUSED, engine.getState());
                        DialogPane pane = Window.getWindows().stream().filter(Window::isShowing)
                                .map(w -> w.getScene().getRoot()).filter(r -> r instanceof DialogPane)
                                .map(r -> (DialogPane) r).findFirst().orElseThrow();
                        ((Button) pane.lookupButton(ButtonType.OK)).fire();
                    } catch (Throwable error) { resultFailure.set(error); }
                });
                button(view, "결과 보기").fire();
                if (resultFailure.get() != null) throw new AssertionError(resultFailure.get());
                assertEquals(GameState.CLEARING, engine.getState());
                engine.advanceClear(300); view.redraw();
                assertEquals(900, view.getScore()); // 한 줄 100 + 올 클리어 800
                assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label)n).getText().equals("000900")));
                ScoreboardManager manager = new ScoreboardManager(temp.resolve("scores.tsv"));
                for (int i = 1; i <= 11; i++) {
                    manager.saveAndGetRank("Hard" + i, i * 80, 1, GameMode.NORMAL, Difficulty.HARD);
                }
                GameOverView result = new GameOverView(manager);
                scene.setRoot(result);
                result.showResult(view.getScore(), engine.getTotalClearedLines(), config);
                result.applyCss(); result.layout();
                var name = (TextField) result.lookup(".text-field");
                var save = button(result, "저장");
                assertTrue(name.isVisible(), "순위에 들면 이름을 입력할 수 있다");
                assertTrue(save.isDisabled(), "빈 이름은 기존 main과 같이 저장할 수 없다");
                name.setText("HardPlayer");
                save.fire();
                var highlighted = result.lookupAll(".v13-row-new");
                assertEquals(1, highlighted.size(), "방금 저장한 행만 강조한다");
                assertTrue(highlighted.iterator().next().lookupAll(".label").stream()
                        .anyMatch(n -> n instanceof Label label && label.getText().equals("HardPlayer")));
                assertEquals(10, result.lookupAll(".v13-row").size()
                                + result.lookupAll(".v13-row-dark").size() + highlighted.size(),
                        "게임 종료 순위표에도 상위 10개를 표시한다");
                AtomicBoolean mainMenuRequested = new AtomicBoolean();
                result.setOnMainMenu(() -> mainMenuRequested.set(true));
                result.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false));
                result.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
                assertTrue(mainMenuRequested.get(), "Game-over action buttons should support keyboard navigation");
                assertEquals(900, manager.getHighScore(GameMode.NORMAL, Difficulty.HARD));
                assertEquals(10, manager.getRecords(GameMode.NORMAL, Difficulty.HARD).size());
                assertEquals(0, manager.getHighScore(GameMode.NORMAL, Difficulty.NORMAL));
                capture(scene, "result-hard");
                ScoreboardView records = new ScoreboardView(manager);
                scene.setRoot(records); records.applyCss(); records.layout();
                assertTrue(records.lookupAll(".scroll-pane").isEmpty(), "스코어보드에 스크롤을 두지 않는다");
                assertEquals(GameMode.NORMAL, records.selectedMode());
                assertEquals(Difficulty.NORMAL, records.selectedDifficulty());
                records.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                assertEquals(GameMode.ITEM, records.selectedMode());
                records.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, false, false));
                assertEquals(GameMode.NORMAL, records.selectedMode());
                records.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false));
                assertEquals(Difficulty.HARD, records.selectedDifficulty());
                records.applyCss(); records.layout();
                assertTrue(records.lookupAll(".label").stream().anyMatch(n -> ((Label)n).getText().equals("HardPlayer")));
                assertEquals(10, records.lookupAll(".scoreboard-rank").size(), "기록 10개가 모두 보인다");
                capture(scene, "scoreboard-hard");
            } finally { stage.close(); }
        });
    }

    @Test void smallBombIsAnnouncedInNextAndWorksInBothPalettes() throws Exception {
        onFx(() -> {
            GameEngine engine = new GameEngine(new Board(), null,
                    new GameConfig(GameMode.ITEM, Difficulty.NORMAL),
                    () -> new Tetromino(TetrominoType.O, 0, 3), new StandardScoringPolicy(),
                    piece -> piece.attachItem(new com.team10.tetris.game.item.SmallBomb(), 0, 0));
            // 실제 엔진의 줄 삭제/10줄 경계를 통해 지급한다.
            for (int count : new int[] {4, 4, 2}) {
                Board board = engine.getBoard();
                for (int r = 0; r < Board.HEIGHT; r++)
                    for (int c = 0; c < Board.WIDTH; c++) board.setCell(r, c, 0);
                for (int r = Board.HEIGHT - count; r < Board.HEIGHT; r++)
                    for (int c = 0; c < Board.WIDTH; c++) if (c != 4) board.setCell(r, c, 1);
                Tetromino piece = new Tetromino(TetrominoType.I, 16, 4);
                piece.rotateClockwise(); engine.setCurrentBlock(piece);
                engine.moveDown(); engine.advanceClear(300);
            }
            GameView view = new GameView(engine);
            Stage stage = new Stage();
            Scene scene = new Scene(view, 960, 640);
            stage.setScene(scene); stage.show();
            try {
                view.redraw();
                assertEquals(10, engine.getTotalClearedLines());
                assertTrue(((Label) view.lookup("#next-item-description")).getText().startsWith("작은 폭탄"));
                capture(scene, "small-bomb-next");
                view.setColorBlindMode(true);
                capture(scene, "small-bomb-next-colorblind");
                var predicted = engine.snapshot().nextBlock().item();
                view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false));
                assertEquals(predicted, engine.snapshot().currentBlock().item());
                assertEquals("", ((Label) view.lookup("#next-item-description")).getText());
                capture(scene, "small-bomb-active-colorblind");

                Board board = engine.getBoard();
                for (int r = 0; r < Board.HEIGHT; r++)
                    for (int c = 0; c < Board.WIDTH; c++) board.setCell(r, c, 0);
                board.lock(new Tetromino(TetrominoType.I, 17, 3));
                board.lock(new Tetromino(TetrominoType.O, 18, 0));
                board.setCell(18, 4, 1);
                Tetromino bomb = new Tetromino(TetrominoType.I, 19, 3);
                bomb.attachItem(new com.team10.tetris.game.item.SmallBomb(), 0, 1);
                engine.setCurrentBlock(bomb);
                view.setColorBlindMode(false);
                capture(scene, "small-bomb-before");
                int score = engine.getScore();
                view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false));
                assertEquals(GameState.ITEM_EFFECT, engine.getState());
                assertEquals(1, board.getCell(18, 4), "Wait for the flash before removing cells");
                assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label)n).getText().equals("BOOM!")));
                capture(scene, "small-bomb-flash-on");
                var canvas = view.getBoardCanvas();
                int bright = boardPixel(canvas, 18, 4);
                int outside = boardPixel(canvas, 17, 4);
                GameController animation = new GameController(engine);
                animation.pause(); view.redraw();
                animation.advance(1000); view.redraw();
                assertEquals(GameState.PAUSED, engine.getState());
                assertEquals(bright, boardPixel(canvas, 18, 4));
                animation.resume(); view.redraw();
                assertEquals(GameState.ITEM_EFFECT, engine.getState());
                animation.advance(75); view.redraw();
                assertNotEquals(bright, boardPixel(canvas, 18, 4));
                assertEquals(outside, boardPixel(canvas, 17, 4));
                capture(scene, "small-bomb-flash-off");
                animation.advance(75); view.redraw();
                view.setColorBlindMode(true);
                capture(scene, "small-bomb-flash-colorblind");
                view.setColorBlindMode(false);
                animation.advance(150); view.redraw();
                assertEquals(score, engine.getScore());
                assertEquals(1, board.getCell(17, 4));
                assertEquals(0, board.getCell(18, 4));
                assertEquals(0, board.getCell(19, 4));
                assertEquals(1, board.getCell(19, 6));
                capture(scene, "small-bomb-after");
            } finally {
                scene.setRoot(new javafx.scene.layout.Pane());
                stage.close();
            }
        });
    }

    @Test void unreadableScoreFileShowsErrorAndKeepsSaveRetry() throws Exception {
        Path file = temp.resolve("scores.tsv");
        Files.write(file, new byte[] {(byte) 0xC3, (byte) 0x28}); // UTF-8로 읽을 수 없는 바이트
        onFx(() -> {
            ScoreboardManager manager = new ScoreboardManager(file);
            GameOverView result = new GameOverView(manager);
            new Scene(result, 960, 640);
            result.showResult(1000, 1, GameConfig.DEFAULT);
            result.applyCss(); result.layout();
            TextField name = (TextField) result.lookup(".text-field");
            assertTrue(name.getParent().isVisible(), "읽기 실패를 순위 미달로 처리하면 저장 기회가 사라진다");
            assertTrue(labels(result).stream().anyMatch(text -> text.contains("기록 파일을 읽지 못했습니다")));
            assertTrue(labels(result).contains("-"), "최고 점수를 0이 아니라 알 수 없음으로 표시");
            assertFalse(labels(result).contains("0"));

            name.setText("Retry");
            button(result, "저장").fire();
            assertTrue(labels(result).stream().anyMatch(text -> text.contains("저장하지 못했습니다")));
            assertTrue(name.getParent().isVisible());

            Files.writeString(file, ""); // 사용자가 파일 문제를 해결한 뒤 같은 화면에서 다시 저장
            button(result, "저장").fire();
            assertFalse(name.getParent().isVisible());
            assertEquals(1000, manager.getHighScore(GameMode.NORMAL, Difficulty.NORMAL));
        });
    }

    @Test void portraitGameOverStacksTheResultNameEntryButtonsAndTopFiveRecords() throws Exception {
        onFx(() -> {
            ScoreboardManager manager = new ScoreboardManager(temp.resolve("portrait-over.tsv"));
            for (int i = 1; i <= 7; i++) manager.saveAndGetRank("P" + i, 10_000 * i, i, GameMode.NORMAL, Difficulty.NORMAL);
            GameOverView result = new GameOverView(manager);
            java.util.concurrent.atomic.AtomicInteger quit = new java.util.concurrent.atomic.AtomicInteger();
            result.setOnQuit(quit::incrementAndGet);
            Scene scene = new Scene(result, 640, 900);
            result.showResult(45_000, 12, GameConfig.DEFAULT);
            result.applyCss(); result.layout(); result.applyCss(); result.layout();
            assertTrue(result.portrait());
            Button restart = button(result, "다시 시작"), menu = button(result, "시작 화면으로"), exit = button(result, "게임 종료");
            assertTrue(exit.isVisible(), "세로 화면에는 게임 종료 버튼이 있다");
            double y = restart.localToScene(restart.getBoundsInLocal()).getMinY();
            assertEquals(y, menu.localToScene(menu.getBoundsInLocal()).getMinY(), 1, "세 버튼이 한 줄에 있다");
            assertEquals(y, exit.localToScene(exit.getBoundsInLocal()).getMinY(), 1);
            exit.fire();
            assertEquals(1, quit.get());
            TextField name = (TextField) result.lookup(".text-field");
            assertTrue(name.getParent().isVisible(), "순위에 들면 이름 입력이 있다");
            long records = labels(result).stream().filter(text -> text.matches("P[0-9]")).count();
            assertEquals(5, records, "세로 화면의 순위표는 위쪽 5개만 보인다: " + labels(result));
            capture(scene, "game-over-640x900");
            name.setText("ME");
            button(result, "저장").fire();
            capture(scene, "game-over-saved-640x900");
            scene.setRoot(new javafx.scene.layout.Pane());
        });
    }

    private static java.util.List<String> labels(Parent root) {
        return root.lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
    }
}
