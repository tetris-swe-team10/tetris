package com.team10.tetris.p2p;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.team10.tetris.game.Board;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.VersusResult;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.BoardRenderer;

import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * P2P 대전 화면: 왼쪽 내 보드, 오른쪽 상대 보드(받은 최신 상태). 조작 키는 1인 게임 설정과 같다.
 * 결과가 나오면 결과와 [대기실로] 버튼을 보여 준다(D-012). 연결이 끊겼으면 [처음 화면으로]만 보여 준다.
 * 같은 PC 대전 화면의 스타일(local-versus.css)과 공용 렌더러를 쓴다.
 */
public final class P2pGameView extends BorderPane {

    private static final int FIRST_REPEAT_MS = 200;
    private static final int REPEAT_MS = 100;

    private final P2pMatch match;
    private final BoardRenderer renderer;
    private final GameKeyBindings keys;
    private final Runnable onBackToLobby;
    private final Runnable onLeaveAfterDisconnect;
    private final Canvas[] boards = {new Canvas(220, 440), new Canvas(220, 440)};
    private final Canvas[] next = {new Canvas(100, 80), new Canvas(100, 80)};
    private final Canvas[] pending = {new Canvas(70, 70), new Canvas(70, 70)};
    private final Label[] scores = {new Label(), new Label()};
    private final Label status = new Label();
    private final Label resultText = new Label();
    private final Button resultButton = new Button();
    private final VBox resultBox = new VBox(10, resultText, resultButton);
    private final Set<KeyCode> held = new HashSet<>();
    private final Map<KeyCode, Integer> repeatAfterMs = new HashMap<>();
    private final AnimationTimer timer;
    private java.util.function.Consumer<P2pMatch.Outcome> onOutcome = outcome -> { };
    private boolean outcomeReported;

    public P2pGameView(P2pMatch match, BoardRenderer renderer, GameKeyBindings keys,
            Runnable onBackToLobby, Runnable onLeaveAfterDisconnect) {
        this.match = Objects.requireNonNull(match);
        this.renderer = Objects.requireNonNull(renderer);
        this.keys = Objects.requireNonNull(keys);
        this.onBackToLobby = Objects.requireNonNull(onBackToLobby);
        this.onLeaveAfterDisconnect = Objects.requireNonNull(onLeaveAfterDisconnect);
        AppFonts.apply(this);
        getStyleClass().add("local-versus");
        getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/local-versus.css")).toExternalForm());

        String me = match.role() == P2pRole.SERVER ? "나 (서버)" : "나 (클라이언트)";
        String peer = match.role() == P2pRole.SERVER ? "상대 (클라이언트)" : "상대 (서버)";
        HBox players = new HBox(24, player(0, me), player(1, peer));
        players.setAlignment(Pos.CENTER);
        ScrollPane scroll = new ScrollPane(players);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.viewportBoundsProperty().addListener((observable, old, bounds) -> {
            double cell = Math.max(8, Math.min(32, Math.min((bounds.getWidth() - 260) / 20, (bounds.getHeight() - 110) / 20)));
            for (Canvas board : boards) {
                board.setWidth(cell * Board.WIDTH);
                board.setHeight(cell * Board.HEIGHT);
            }
            redraw();
        });
        setCenter(scroll);
        setTop(status);

        resultBox.setAlignment(Pos.CENTER);
        resultBox.setVisible(false);
        resultBox.setManaged(false);
        resultButton.setOnAction(event -> leave());
        setBottom(resultBox);

        setFocusTraversable(true);
        addEventFilter(KeyEvent.KEY_PRESSED, this::onKeyPressed);
        addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            held.remove(event.getCode());
            repeatAfterMs.remove(event.getCode());
        });
        timer = new AnimationTimer() {
            private long previous;

            @Override
            public void handle(long now) {
                if (previous == 0) previous = now;
                int elapsed = (int) Math.min(Integer.MAX_VALUE, (now - previous) / 1_000_000);
                advanceFrame(elapsed);
                previous += elapsed * 1_000_000L;
            }
        };
        sceneProperty().addListener((observable, old, scene) -> {
            held.clear();
            repeatAfterMs.clear();
            if (scene == null) {
                timer.stop();
            } else {
                timer.start();
                requestFocus();
            }
        });
        focusedProperty().addListener((observable, old, focused) -> {
            if (!focused) {
                held.clear();
                repeatAfterMs.clear();
            }
        });
        match.setOnChange(this::redraw);
        redraw();
    }

    private VBox player(int index, String title) {
        VBox info = new VBox(4, new Label("NEXT"), next[index], new Label("받은 공격"), pending[index]);
        HBox area = new HBox(8, boards[index], info);
        return new VBox(8, new Label(title), scores[index], area);
    }

    /** 승패가 정해진 순간 한 번만 결과를 전달한다(도전과제 기록용). */
    public void setOnOutcome(java.util.function.Consumer<P2pMatch.Outcome> onOutcome) {
        this.onOutcome = Objects.requireNonNull(onOutcome);
    }

    /** 결과 화면에서 버튼을 누르거나 Enter. 끊겼으면 첫 화면, 아니면 대기실. */
    private void leave() {
        if (match.result().isEmpty()) return;
        timer.stop();
        if (match.disconnected()) onLeaveAfterDisconnect.run();
        else onBackToLobby.run();
    }

    private void onKeyPressed(KeyEvent event) {
        if (match.result().isPresent()) {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                leave();
                event.consume();
            }
            return;
        }
        Optional<GameCommand> command = commandFor(event);
        if (command.isEmpty()) return;
        if (held.add(event.getCode())) {
            match.handle(command.get());
            if (command.get() != GameCommand.HARD_DROP && command.get() != GameCommand.ROTATE) {
                repeatAfterMs.put(event.getCode(), FIRST_REPEAT_MS);
            }
        }
        redraw();
        event.consume();
    }

    private Optional<GameCommand> commandFor(KeyEvent event) {
        boolean modifier = event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown();
        return GameKeyInput.resolve(event.getCode(), modifier, keys, false)
                .filter(GameKeyInput.Action.Command.class::isInstance)
                .map(action -> ((GameKeyInput.Action.Command) action).command());
    }

    /** 한 프레임: 경과 시간 진행과 누르고 있는 키 반복. */
    void advanceFrame(int elapsedMs) {
        match.advance(elapsedMs);
        if (match.result().isEmpty()) {
            for (KeyCode code : List.copyOf(held)) {
                Integer until = repeatAfterMs.get(code);
                if (until == null) continue;
                int left = until - elapsedMs;
                while (left <= 0) {
                    keys.commandFor(code).ifPresent(match::handle);
                    left += REPEAT_MS;
                }
                repeatAfterMs.put(code, left);
            }
        }
        redraw();
    }

    /** 현재 상태로 다시 그린다. */
    public void redraw() {
        draw(0, match.mySnapshot());
        match.opponentSnapshot().ifPresentOrElse(snapshot -> draw(1, snapshot), this::drawWaitingOpponent);
        status.setText(statusText());
        Optional<P2pMatch.Outcome> outcome = match.outcome();
        if (outcome.isPresent() && !outcomeReported) {
            outcomeReported = true;
            onOutcome.accept(outcome.get());
        }
        resultBox.setVisible(outcome.isPresent());
        resultBox.setManaged(outcome.isPresent());
        outcome.ifPresent(value -> {
            resultText.setText(resultText(value, match.result().orElseThrow()));
            resultButton.setText(match.disconnected() ? "처음 화면으로" : "대기실로");
        });
    }

    private void draw(int index, GameSnapshot snapshot) {
        renderer.drawBoard(boards[index], snapshot);
        renderer.drawNext(next[index], snapshot);
        renderer.drawPendingAttack(pending[index], snapshot.pendingAttack());
        scores[index].setText("점수 " + snapshot.score() + " · 삭제 " + snapshot.totalClearedLines() + "줄");
    }

    private void drawWaitingOpponent() {
        for (Canvas canvas : new Canvas[] {boards[1], next[1], pending[1]}) {
            GraphicsContext g = canvas.getGraphicsContext2D();
            g.setFill(Color.web("#050b14"));
            g.fillRect(0, 0, canvas.getWidth(), canvas.getHeight());
        }
        scores[1].setText("상대 화면을 기다리는 중");
    }

    private String statusText() {
        String mode = match.config().rule().label() + " · " + match.config().difficulty();
        if (match.result().isPresent()) return mode + " · 게임 종료";
        if (match.waitingForResult()) return mode + " · 결과 확인 중…";
        long remaining = match.remainingTimeMs();
        return remaining < 0 ? mode : mode + " · 남은 시간 " + ((remaining + 999) / 1000) + "초";
    }

    static String resultText(P2pMatch.Outcome outcome, VersusResult result) {
        String reason = result.reason() == VersusResult.Reason.TIME_UP ? " (시간 종료, 점수 비교)" : "";
        return switch (outcome) {
            case WIN -> "승리!" + reason;
            case LOSE -> "패배" + reason;
            case DRAW -> "무승부" + reason;
            case DISCONNECTED -> "상대와의 연결이 끊겼습니다.";
        };
    }
}
