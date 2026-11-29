package com.team10.tetris.ui;

import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.score.GameRecord;
import com.team10.tetris.score.ScoreboardManager;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.geometry.Pos;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * 저장된 기록을 난이도와 모드별로 보여주는 화면. V12 Wall Siege A4 시안(960x640)을 창 크기에 맞춰 확대·축소한다.
 * 스크롤 없이 위쪽 10개를 모두 보이도록 기록이 많으면 줄 간격을 줄인다.
 */
public final class ScoreboardView extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final double ROWS_TOP = 56, ROWS_HEIGHT = 348, MAX_PITCH = 64;
    private static final double[] COLUMN_X = {22, 108, 328, 478, 598, 718};
    private static final String[] COLUMN_NAMES = {"순위", "플레이어", "점수", "삭제 줄", "난이도", "모드"};

    private final ScoreboardManager manager;
    private final Pane table = new Pane();
    private final Pane rows = new Pane();
    private final Label summary = new Label();
    private final Map<Difficulty, Button> difficultyChips = new EnumMap<>(Difficulty.class);
    private final Button itemChip = new Button();
    private final Button backButton = new Button("시작 화면");
    private GameMode mode = GameMode.NORMAL;
    private Difficulty difficulty = Difficulty.NORMAL;
    private Runnable onBackRequested = () -> {};

    public ScoreboardView(ScoreboardManager manager) {
        AppFonts.apply(this);
        this.manager = manager;
        getStyleClass().add("scoreboard-screen");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/scoreboard.css")).toExternalForm());

        Label title = at(display(new Label("LEADERBOARD"), "scoreboard-title"), 56, 32);
        summary.getStyleClass().add("scoreboard-eyebrow");
        at(summary, 58, 84);

        List<Node> nodes = new java.util.ArrayList<>(List.of(title, summary));
        for (Difficulty value : Difficulty.values()) {
            Button chip = chip(98 * value.ordinal() + 520);
            chip.setOnAction(event -> { difficulty = value; refresh(); requestFocus(); });
            difficultyChips.put(value, chip);
            nodes.add(chip);
        }
        Button item = itemChip;
        chip(item, 814);
        item.setOnAction(event -> { mode = mode == GameMode.ITEM ? GameMode.NORMAL : GameMode.ITEM; refresh(); requestFocus(); });
        nodes.add(item);

        table.getStyleClass().add("scoreboard-table");
        size(table, 848, 420);
        at(table, 56, 120);
        buildTableFrame();
        nodes.add(table);

        backButton.getStyleClass().add("scoreboard-back");
        backButton.setStyle(DISPLAY_FONT);
        size(backButton, 180, 44);
        backButton.setOnAction(event -> onBackRequested.run());
        at(backButton, 724, 552);
        nodes.add(backButton);

        Region wall = new Region();
        wall.getStyleClass().add("scoreboard-wall");
        Region dim = new Region();
        dim.getStyleClass().add("scoreboard-dim");
        DesignStage stage = new DesignStage();
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(nodes.toArray(new Node[0]));
        setCenter(stage);

        setFocusTraversable(true);
        addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            KeyCode key = event.getCode();
            if (key == KeyCode.ESCAPE || key == KeyCode.ENTER) onBackRequested.run();
            else if (key == KeyCode.LEFT || key == KeyCode.A) moveDifficulty(-1);
            else if (key == KeyCode.RIGHT || key == KeyCode.D) moveDifficulty(1);
            else if (key == KeyCode.UP || key == KeyCode.W || key == KeyCode.DOWN || key == KeyCode.S) toggleMode();
            else return;
            event.consume();
        });
        sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene != null) javafx.application.Platform.runLater(this::requestFocus);
        });
        refresh();
    }

    public GameMode selectedMode() { return mode; }

    public Difficulty selectedDifficulty() { return difficulty; }

    private void moveDifficulty(int step) {
        Difficulty[] all = Difficulty.values();
        difficulty = all[Math.floorMod(difficulty.ordinal() + step, all.length)];
        refresh();
    }

    private void toggleMode() {
        mode = mode == GameMode.ITEM ? GameMode.NORMAL : GameMode.ITEM;
        refresh();
    }

    public void setOnBackRequested(Runnable callback) {
        onBackRequested = callback != null ? callback : () -> {};
    }

    public void refresh() {
        for (Difficulty value : Difficulty.values()) {
            Button chip = difficultyChips.get(value);
            chip.setText(symbol(value) + " " + value.toString().toUpperCase());
            chip.pseudoClassStateChanged(SELECTED, value == difficulty);
        }
        itemChip.setText("✦ ITEM");
        itemChip.pseudoClassStateChanged(SELECTED, mode == GameMode.ITEM);
        rows.getChildren().clear();
        try {
            List<GameRecord> records = manager.getTopRecords(mode, difficulty, ScoreboardManager.MAX_RECORDS);
            summary.setText("HIGH SCORE  " + String.format("%06d", manager.getHighScore(mode, difficulty)));
            if (records.isEmpty()) {
                Label empty = at(display(new Label("아직 게임 기록이 없습니다."), "scoreboard-empty-title"), 0, 149);
                empty.getStyleClass().add(0, "scoreboard-empty");

                empty.setPrefWidth(848);
                empty.setAlignment(Pos.CENTER);
                Label help = at(new Label("1인 게임을 끝내고 이름을 저장하면 모드·난이도별로 여기에 쌓입니다."), 0, 189);
                help.getStyleClass().add("scoreboard-empty-help");
                help.setPrefWidth(848);
                help.setAlignment(Pos.CENTER);
                rows.getChildren().addAll(empty, help);
                return;
            }
            double pitch = Math.min(MAX_PITCH, ROWS_HEIGHT / records.size());
            for (int index = 0; index < records.size(); index++) {
                double top = ROWS_TOP + pitch * index;
                if (index == 0) {
                    Region highlight = at(new Region(), 14, top);
                    highlight.getStyleClass().add("scoreboard-highlight");
                    size(highlight, 816, pitch - 12);
                    rows.getChildren().add(highlight);
                }
                double textTop = top + (pitch - 12 - 20) / 2;
                GameRecord record = records.get(index);
                String[] values = {String.format("%02d", index + 1), record.playerName(), String.format("%06d", record.score()),
                    String.valueOf(record.clearedLines()), record.difficulty().toString().toUpperCase(),
                    record.mode() == GameMode.ITEM ? "아이템" : "일반"};
                for (int column = 0; column < values.length; column++) {
                    Label cell = at(new Label(values[column]), COLUMN_X[column], textTop);
                    cell.getStyleClass().add("scoreboard-cell");
                    if (column == 0 || column == 2) {
                        cell.setStyle(DISPLAY_FONT);
                        cell.getStyleClass().add(column == 0 ? "scoreboard-rank" : "scoreboard-score");
                        if (column == 0 && index < 3) cell.getStyleClass().add("scoreboard-rank-top");
                    }
                    rows.getChildren().add(cell);
                }
            }
        } catch (IOException exception) {
            summary.setText("기록을 불러올 수 없습니다.");
            Label error = at(new Label(exception.getMessage()), 22, 70);
            error.getStyleClass().add("scoreboard-empty");
            rows.getChildren().add(error);
        }
    }

    private void buildTableFrame() {
        Region highlight = new Region();
        highlight.getStyleClass().add("scoreboard-top-line");
        size(highlight, 844, 1);
        table.getChildren().add(highlight);
        for (double[] corner : new double[][] {{8, 8}, {836, 8}, {8, 408}, {836, 408}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            table.getChildren().add(rivet);
        }
        for (int column = 0; column < COLUMN_NAMES.length; column++) {
            Label head = at(new Label(COLUMN_NAMES[column]), COLUMN_X[column], 16);
            head.getStyleClass().add("scoreboard-head");
            table.getChildren().add(head);
        }
        Region divider = at(new Region(), 14, 44);
        divider.getStyleClass().add("scoreboard-divider");
        size(divider, 816, 1);
        table.getChildren().addAll(divider, rows);
    }

    private static String symbol(Difficulty value) {
        return switch (value) {
            case EASY -> "◆";
            case NORMAL -> "●";
            case HARD -> "▲";
        };
    }

    private Button chip(double x) {
        return chip(new Button(), x);
    }

    private Button chip(Button chip, double x) {
        chip.getStyleClass().add("scoreboard-chip");
        chip.setFocusTraversable(false);
        size(chip, 92, 32);
        at(chip, x, 40);
        return chip;
    }

    private static void size(Region region, double width, double height) {
        region.setMinSize(width, height);
        region.setPrefSize(width, height);
        region.setMaxSize(width, height);
    }

    private static <T extends Node> T at(T node, double x, double y) {
        node.relocate(x, y);
        return node;
    }

    private static Label display(Label label, String styleClass) {
        label.getStyleClass().add(styleClass);
        label.setStyle(DISPLAY_FONT);
        return label;
    }
}
