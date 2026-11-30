package com.team10.tetris.ui;

import com.team10.tetris.controller.AppController;
import com.team10.tetris.game.*;
import com.team10.tetris.score.ScoreboardManager;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.SettingsManager;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

    @ParameterizedTest
    @EnumSource(value = GameMode.class, names = {"NORMAL", "ITEM"})
    void startMenuLeadsToModeScreenAndPlaysWallBeforeGameStarts(GameMode mode) throws Exception {
        var stageRef = new AtomicReference<Stage>();
        var gameReady = new CountDownLatch(1);
        try {
            onFx(() -> {
                Stage stage = new Stage();
                stageRef.set(stage);
                new AppController(stage, new GameSettings(new SettingsManager(temp.resolve("settings.properties"))),
                        new ScoreboardManager(temp.resolve("scores.tsv"))).start();
                Scene scene = stage.getScene();
                scene.getRoot().applyCss();
                assertInstanceOf(StartScreen.class, scene.getRoot());
                button(scene.getRoot(), "게임 시작").fire();
                ModeSelectionScreen modes = assertInstanceOf(ModeSelectionScreen.class, scene.getRoot());
                capture(scene, "mode-selection");
                modes.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                assertEquals(Difficulty.HARD, modes.selectedDifficulty());
                scene.rootProperty().addListener((observable, previous, current) -> {
                    if (current instanceof GameView) gameReady.countDown();
                });
                String start = mode == GameMode.NORMAL ? "일반 모드 시작" : "아이템 모드 시작";
                Button startButton = button(modes, start);
                startButton.fire();
                Parent entrance = scene.getRoot();
                assertNotNull(entrance.lookup("#solo-block-wall-transition"));
                startButton.fire();
                assertSame(entrance, scene.getRoot(), "시작을 연속해 눌러도 전환은 하나만 실행");
            });
            assertTrue(gameReady.await(5, TimeUnit.SECONDS), "벽이 걷히면 게임 화면으로 전환");
            onFx(() -> {
                Scene scene = stageRef.get().getScene();
                GameView view = assertInstanceOf(GameView.class, scene.getRoot());
                assertEquals(mode, view.getEngine().getConfig().mode());
                assertEquals(Difficulty.HARD, view.getEngine().getConfig().difficulty());
                assertEquals(0, view.getScore());
                assertTrue(view.lookupAll(".combo-box").isEmpty(), "No in-game difficulty editing");
                view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                assertEquals(1, view.getScore());
                capture(scene, "game-hard-" + mode);
            });
        } finally {
            onFx(() -> {
                Stage stage = stageRef.get();
                if (stage != null) {
                    stage.getScene().setRoot(new javafx.scene.layout.Pane());
                    stage.close();
                }
            });
        }
    }

    /** 벽 전환 중에는 자동 낙하와 플레이 시간이 멈추고, 화면이 드러난 뒤에야 흐른다. */
    @Test void deferredStartHoldsGravityAndPlayTimeUntilEntranceFinishes() throws Exception {
        var stageRef = new AtomicReference<Stage>();
        var viewRef = new AtomicReference<GameView>();
        var startRow = new java.util.concurrent.atomic.AtomicInteger();
        long waitMs = GameEngine.INITIAL_DROP_INTERVAL_MS + 500L;
        try {
            onFx(() -> {
                GameView view = new GameView(new GameEngine(new GameConfig(GameMode.NORMAL, Difficulty.NORMAL)));
                view.deferStart();
                javafx.scene.layout.StackPane entrance = new javafx.scene.layout.StackPane(view);
                Stage stage = new Stage();
                stage.setScene(new Scene(entrance, 800, 600));
                stage.show();
                stageRef.set(stage);
                viewRef.set(view);
                startRow.set(view.getEngine().getCurrentBlock().getRow());
            });
            Thread.sleep(waitMs);
            onFx(() -> {
                GameView view = viewRef.get();
                assertEquals(startRow.get(), view.getEngine().getCurrentBlock().getRow(), "전환 중 자동 낙하 없음");
                assertEquals(0, view.getPlayTimeMs(), "전환 중 플레이 시간 정지");
                // AppController와 같은 순서: 전환 화면에서 떼고 완료 처리 후 루트로 올린다.
                ((javafx.scene.layout.Pane) view.getParent()).getChildren().remove(view);
                view.finishEntrance();
                stageRef.get().getScene().setRoot(view);
            });
            Thread.sleep(waitMs);
            onFx(() -> {
                GameView view = viewRef.get();
                assertTrue(view.getPlayTimeMs() > 0, "전환 후 플레이 시간 진행");
                assertTrue(view.getEngine().getCurrentBlock().getRow() > startRow.get(), "전환 후 자동 낙하 시작");
            });
        } finally {
            onFx(() -> {
                Stage stage = stageRef.get();
                if (stage != null) {
                    stage.getScene().setRoot(new javafx.scene.layout.Pane());
                    stage.close();
                }
            });
        }
    }

    @Test void normalModeUsesTheSelectedOrientationAndApproachesAsDropSpeedRises() throws Exception {
        onFx(() -> {
            var settings = new GameSettings(new SettingsManager(temp.resolve("solo-portrait.properties")));
            settings.setDisplayMode(DisplayMode.PORTRAIT);
            var engine = new GameEngine(GameConfig.DEFAULT);
            var view = new GameView(engine, settings);
            var scene = new Scene(view, 640, 900);
            view.applyCss();
            view.layout();
            assertEquals(364, view.getBoardCanvas().getWidth());
            var giant = (javafx.scene.image.ImageView) view.lookup("#approaching-giant");
            assertNotNull(giant);
            double distantWidth = giant.getImage().getWidth();
            var gauge = view.lookupAll(".solo-speed-segment");
            assertEquals(5, gauge.size());
            assertEquals(1, gauge.stream().filter(GameFlowTest::filled).count());

            engine.setBaseDropIntervalMs(200);
            view.updateGame(1000);
            assertTrue(giant.getImage().getWidth() > distantWidth);
            assertEquals(5, gauge.stream().filter(GameFlowTest::filled).count());
            var clock = (Label) view.lookup("#play-time");
            assertEquals("00:01", clock.getText());
            capture(scene, "solo-normal-portrait-stage-5");

            Button pause = (Button) view.lookup("#solo-pause");
            assertEquals(AppFonts.FAMILY, pause.getFont().getFamily());
            pause.fire();
            view.applyCss();
            assertEquals(AppFonts.DISPLAY_FAMILY, ((Label) view.lookup(".solo-pause-title")).getFont().getFamily());
            assertTrue(view.lookup(".v13-modal-card").lookupAll(".v13-modal-hint").isEmpty());
            assertTrue(engine.isPaused());
            assertStatusBelowResult(view, "PAUSED");
            view.updateGame(1000);
            assertEquals("00:01", clock.getText());
            assertNotNull(view.lookup(".v13-modal-card"));
            view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));

            assertFalse(engine.isPaused());

            settings.setDisplayMode(DisplayMode.WINDOWED);
            view.returnFromSettings();
            assertEquals(280, view.getBoardCanvas().getWidth());
            assertEquals(340, view.getBoardCanvas().getLayoutX());
            settings.setDisplayMode(DisplayMode.FULL_SCREEN);
            view.returnFromSettings();
            assertEquals(280, view.getBoardCanvas().getWidth());
            assertTrue(view.getBoardCanvas().getLayoutX() > 340);
            scene.setRoot(new javafx.scene.layout.Pane());
        });
    }

    @Test void portraitItemModeSharesTheBoardAndAllFiveGiantStages() throws Exception {
        onFx(() -> {
            var settings = new GameSettings(new SettingsManager(temp.resolve("item-portrait.properties")));
            settings.setDisplayMode(DisplayMode.PORTRAIT);
            var engine = new GameEngine(new GameConfig(GameMode.ITEM, Difficulty.NORMAL));
            var view = new GameView(engine, settings);
            var scene = new Scene(view, 640, 900);
            view.applyCss(); view.layout();
            assertEquals(364, view.getBoardCanvas().getWidth());
            assertNotNull(view.lookup("#solo-item-progress"));
            var giant = (javafx.scene.image.ImageView) view.lookup("#approaching-giant");
            var gauge = view.lookupAll(".solo-speed-segment");
            double previousWidth = 0;
            int stage = 0;
            for (int interval : new int[] {1000, 840, 680, 520, 360}) {
                engine.setBaseDropIntervalMs(interval);
                view.redraw();
                assertEquals(++stage, gauge.stream().filter(GameFlowTest::filled).count());
                assertTrue(giant.getImage().getWidth() > previousWidth);
                previousWidth = giant.getImage().getWidth();
            }
            capture(scene, "solo-item-portrait-stage-5");
            scene.setRoot(new javafx.scene.layout.Pane());
        });
    }

    private void assertStatusBelowResult(GameView view, String expected) {
        view.applyCss();
        view.layout();
        var status = (Label) view.lookup("#solo-game-status");
        var result = button(view, "결과 보기");
        assertEquals(expected, status.getText());
        assertEquals(AppFonts.NUMERIC_FAMILY, status.getFont().getFamily());
        assertEquals(18, status.getFont().getSize());
        var fullText = new javafx.scene.text.Text(expected);
        fullText.setFont(status.getFont());
        assertTrue(status.getWidth() >= Math.floor(fullText.getLayoutBounds().getWidth()),
                "상태 문구 전체가 한 줄에 들어가야 한다");
        assertTrue(status.localToScene(status.getLayoutBounds()).getMinY()
                > result.localToScene(result.getLayoutBounds()).getMaxY());
    }

    private static boolean filled(Node node) {
        return node.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("filled"));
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
                assertStatusBelowResult(view, "LINE CLEAR");
                capture(scene, "line-clear");
                button(view, "결과 보기").fire();
                assertNotNull(view.lookup(".v13-modal-card"));
                assertEquals(GameState.PAUSED, engine.getState());
                view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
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

    @Test void lineItemHighlightsTheClearingRowInGold() throws Exception {
        onFx(() -> {
            var config = new GameConfig(GameMode.ITEM, Difficulty.NORMAL);
            var engine = new GameEngine(config);
            var piece = new Tetromino(TetrominoType.I, 19, 3);
            piece.attachItem(new com.team10.tetris.game.item.LineClearItem(), 0, 1);
            engine.setCurrentBlock(piece);
            var view = new GameView(engine);
            engine.moveDown();
            assertEquals(GameState.CLEARING, engine.getState());
            assertNull(engine.snapshot().currentBlock());
            view.redraw();
            int color = boardPixel(view.getBoardCanvas(), 19, 0);
            assertTrue(((color >> 8) & 255) > (color & 255) + 40, "줄 삭제 발동은 황금색");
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
            engine.configureDemoItems(true, 10);
            GameView view = new GameView(engine);
            Stage stage = new Stage();
            Scene scene = new Scene(view, 960, 640);
            stage.setScene(scene); stage.show();
            try {
                view.redraw();
                assertEquals(10, engine.getTotalClearedLines());
                assertEquals("작은 폭탄", ((Label) view.lookup("#next-item-name")).getText());
                assertTrue(((Label) view.lookup("#next-item-description")).getText().contains("주변 3×3 삭제"));
                view.applyCss();
                view.layout();
                Node itemName = view.lookup("#next-item-name");
                Node itemDescription = view.lookup("#next-item-description");
                double nameBottom = itemName.localToScene(itemName.getLayoutBounds()).getMaxY();
                double descriptionTop = itemDescription.localToScene(itemDescription.getLayoutBounds()).getMinY();
                assertTrue(descriptionTop - nameBottom >= 4, "아이템 이름과 설명 사이에 여백이 있어야 한다");
                capture(scene, "small-bomb-next");
                view.setColorBlindMode(true);
                capture(scene, "small-bomb-next-colorblind");
                assertEquals("작은 폭탄", ((Label) view.lookup("#next-item-name")).getText());
                assertTrue(((Label) view.lookup("#next-item-description")).getText().contains("주변 3×3 삭제"));
                var predicted = engine.snapshot().nextBlock().item();
                view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false));
                assertEquals(predicted, engine.snapshot().currentBlock().item());
                assertEquals("", ((Label) view.lookup("#next-item-name")).getText());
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
                assertStatusBelowResult(view, "BOOM!");
                capture(scene, "small-bomb-flash-on");
                var canvas = view.getBoardCanvas();
                assertNull(engine.snapshot().currentBlock());
                int bright = boardPixel(canvas, 18, 4);
                assertTrue(((bright >> 16) & 255) > ((bright >> 8) & 255) + 30, "폭탄 발동은 주황색");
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
            assertTrue(name.isDisabled());
            assertEquals(1000, manager.getHighScore(GameMode.NORMAL, Difficulty.NORMAL));
        });
    }

    @Test void portraitGameOverShowsTheBoardAndBothLeaderboardColumns() throws Exception {
        onFx(() -> {
            ScoreboardManager manager = new ScoreboardManager(temp.resolve("portrait-over.tsv"));
            for (int i = 1; i <= 7; i++) manager.saveAndGetRank("P" + i, 10_000 * i, i, GameMode.NORMAL, Difficulty.NORMAL);
            GameOverView result = new GameOverView(manager);
            Scene scene = new Scene(result, 640, 900);
            var quit = new java.util.concurrent.atomic.AtomicInteger();
            result.setOnQuit(quit::incrementAndGet);
            GameEngine finished = new GameEngine(GameConfig.DEFAULT);
            finished.setBaseDropIntervalMs(200);
            result.showResult(45_000, 12, GameConfig.DEFAULT, finished.snapshot(), 74_000);
            result.applyCss(); result.layout(); result.applyCss(); result.layout();
            assertTrue(result.portrait());
            assertEquals("01:14", ((Label) result.lookup("#result-play-time")).getText());
            assertTrue(((javafx.scene.image.ImageView) result.lookup("#approaching-giant")).getImage().getWidth() > 300);
            Button restart = button(result, "다시 시작"), menu = button(result, "시작 화면으로");
            double y = restart.localToScene(restart.getBoundsInLocal()).getMinY();
            assertEquals(y, menu.localToScene(menu.getBoundsInLocal()).getMinY(), 1);
            Button exit = button(result, "게임 종료");
            assertEquals(y, exit.localToScene(exit.getBoundsInLocal()).getMinY(), 1);
            exit.fire();
            assertEquals(1, quit.get());
            TextField name = (TextField) result.lookup(".text-field");
            assertTrue(name.getParent().isVisible(), "순위에 들면 이름 입력이 있다");
            long records = labels(result).stream().filter(text -> text.matches("P[0-9]")).count();
            assertEquals(7, records, "두 열에 모든 기록을 표시한다");
            capture(scene, "game-over-640x900");
            name.setText("가나다라마바사아자차");
            button(result, "저장").fire();
            assertTrue(name.isDisabled());
            var row = (Parent) result.lookup(".v13-row-new");
            assertNotNull(row);
            result.applyCss(); result.layout();
            Label savedName = (Label) row.lookupAll(".label").stream()
                    .filter(n -> n instanceof Label label && label.getText().equals("가나다라마바사아자차"))
                    .findFirst().orElseThrow();
            assertEquals("가나다라마바사아자차", savedName.getTooltip().getText());
            assertTrue(savedName.getBoundsInParent().getMaxX() < 105, "이름은 NEW 배지 앞에서 끝난다");
            capture(scene, "game-over-saved-640x900");
            scene.setRoot(new javafx.scene.layout.Pane());
        });
    }

    private static java.util.List<String> labels(Parent root) {
        return root.lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
    }
}
