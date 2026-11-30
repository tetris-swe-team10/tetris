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
 * 저장된 기록을 난이도와 모드별로 보여주는 화면. V12 Wall Siege A4 시안(960x640)을 창 크기에 맞춰 확대·축소하고,
 * 창이 세로(너비 &lt; 높이)이면 Final v2 세로 시안(I-P15·16, 640x900)의 배치를 쓴다.
 * 스크롤 없이 위쪽 10개를 모두 보이도록 기록이 많으면 줄 간격을 줄인다.
 */
public final class ScoreboardView extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final double ROWS_TOP = 56, ROWS_HEIGHT = 348, MAX_PITCH = 64, PORTRAIT_PITCH = 58;
    private static final double[] COLUMN_X = {22, 108, 328, 478, 598, 718};
    private static final double[] PORTRAIT_COLUMN_X = {24, 68, 196, 316, 384, 490};
    private static final String[] COLUMN_NAMES = {"순위", "플레이어", "점수", "삭제 줄", "난이도", "모드"};

    private final ScoreboardManager manager;
    private final Pane table = new Pane();
    private final Pane rows = new Pane();
    private final Label summary = new Label();
    private final Map<Difficulty, Button> difficultyChips = new EnumMap<>(Difficulty.class);
    private final Button itemChip = new Button();
    private final Button backButton = new Button("시작 화면");
    private final DesignStage stage = new DesignStage();
    private final java.util.List<Circle> rivets = new java.util.ArrayList<>();
    private final java.util.List<Label> heads = new java.util.ArrayList<>();
    private Label title;
    private Region topLine, divider;
    private final java.util.List<Button> chips = new java.util.ArrayList<>();
    private boolean portrait, laidOut;
    private GameMode mode = GameMode.NORMAL;
    private Difficulty difficulty = Difficulty.NORMAL;
    private Runnable onBackRequested = () -> {};

    public ScoreboardView(ScoreboardManager manager) {
        AppFonts.apply(this);
        this.manager = manager;
        getStyleClass().add("scoreboard-screen");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/scoreboard.css")).toExternalForm());

        title = display(new Label("LEADERBOARD"), "scoreboard-title");
        summary.getStyleClass().add("scoreboard-eyebrow");

        List<Node> nodes = new java.util.ArrayList<>(List.of(title, summary));
        for (Difficulty value : Difficulty.values()) {
            Button chip = chip(new Button());
            chip.setOnAction(event -> { difficulty = value; refresh(); requestFocus(); });
            difficultyChips.put(value, chip);
            nodes.add(chip);
        }
        Button item = itemChip;
        chip(item);
        item.setOnAction(event -> { mode = mode == GameMode.ITEM ? GameMode.NORMAL : GameMode.ITEM; refresh(); requestFocus(); });
        nodes.add(item);

        table.getStyleClass().add("scoreboard-table");
        buildTableFrame();
        nodes.add(table);

        backButton.getStyleClass().add("scoreboard-back");
        backButton.setStyle(DISPLAY_FONT);
        size(backButton, 180, 44);
        backButton.setOnAction(event -> onBackRequested.run());
        nodes.add(backButton);

        Region wall = new Region();
        wall.getStyleClass().add("scoreboard-wall");
        Region dim = new Region();
        dim.getStyleClass().add("scoreboard-dim");
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(nodes.toArray(new Node[0]));
        setCenter(stage);
        applyLayout(false);
        // 창 모양이 바뀌면(가로↔세로) 배치도 바꾼다.
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) ->
                applyLayout(getWidth() > 0 && getWidth() < getHeight());
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);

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

    /** 세로 배치(I-P15)인지. 테스트용. */
    boolean portrait() { return portrait; }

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
                double tableWidth = portrait ? 592 : 848;
                Label empty = at(display(new Label("아직 게임 기록이 없습니다."), "scoreboard-empty-title"), 0, portrait ? 152 : 149);
                empty.getStyleClass().add(0, "scoreboard-empty");

                empty.setPrefWidth(tableWidth);
                empty.setAlignment(Pos.CENTER);
                Label help = at(new Label("1인 게임을 끝내고 이름을 저장하면 모드·난이도별로 여기에 쌓입니다."), 0, portrait ? 190 : 189);
                help.getStyleClass().add("scoreboard-empty-help");
                help.setPrefWidth(tableWidth);
                help.setAlignment(Pos.CENTER);
                rows.getChildren().addAll(empty, help);
                return;
            }
            double pitch = portrait ? PORTRAIT_PITCH : Math.min(MAX_PITCH, ROWS_HEIGHT / records.size());
            double[] columnX = portrait ? PORTRAIT_COLUMN_X : COLUMN_X;
            for (int index = 0; index < records.size(); index++) {
                double top = ROWS_TOP + pitch * index;
                if (index == 0) {
                    Region highlight = at(new Region(), portrait ? 16 : 14, top);
                    highlight.getStyleClass().add("scoreboard-highlight");
                    size(highlight, portrait ? 560 : 816, portrait ? pitch - 8 : pitch - 12);
                    rows.getChildren().add(highlight);
                }
                double textTop = portrait ? top + 10 : top + (pitch - 12 - 20) / 2;
                GameRecord record = records.get(index);
                String[] values = {String.format("%02d", index + 1), record.playerName(), String.format("%06d", record.score()),
                    String.valueOf(record.clearedLines()), record.difficulty().toString().toUpperCase(),
                    record.mode() == GameMode.ITEM ? "아이템" : "일반"};
                for (int column = 0; column < values.length; column++) {
                    Label cell = at(new Label(values[column]), columnX[column], textTop);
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
            Label error = at(new Label(exception.getMessage()), portrait ? 24 : 22, 70);
            error.getStyleClass().add("scoreboard-empty");
            rows.getChildren().add(error);
        }
    }

    private void buildTableFrame() {
        topLine = new Region();
        topLine.getStyleClass().add("scoreboard-top-line");
        table.getChildren().add(topLine);
        for (int i = 0; i < 4; i++) {
            Circle rivet = new Circle(2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            rivets.add(rivet);
            table.getChildren().add(rivet);
        }
        for (String name : COLUMN_NAMES) {
            Label head = new Label(name);
            head.getStyleClass().add("scoreboard-head");
            heads.add(head);
            table.getChildren().add(head);
        }
        divider = new Region();
        divider.getStyleClass().add("scoreboard-divider");
        table.getChildren().addAll(divider, rows);
    }

    // ---- 배치: 가로(V12 A4, 960x640)와 세로(I-P15·16, 640x900) ----

    private void applyLayout(boolean wantPortrait) {
        if (laidOut && portrait == wantPortrait) return;
        laidOut = true;
        portrait = wantPortrait;
        stage.setDesignSize(wantPortrait ? 640 : DesignStage.WIDTH, wantPortrait ? 900 : DesignStage.HEIGHT);
        double tableWidth = wantPortrait ? 592 : 848, tableHeight = wantPortrait ? 652 : 420;
        at(title, wantPortrait ? 24 : 56, wantPortrait ? 20 : 32);
        at(summary, wantPortrait ? 26 : 58, wantPortrait ? 72 : 84);
        for (int i = 0; i < chips.size(); i++) {
            at(chips.get(i), wantPortrait ? 24 + 100 * i : 520 + 98 * i, wantPortrait ? 100 : 40);
        }
        size(table, tableWidth, tableHeight);
        at(table, wantPortrait ? 24 : 56, wantPortrait ? 148 : 120);
        size(topLine, tableWidth - 4, 1);
        double near = wantPortrait ? 10 : 8, far = near + 4;
        double[][] corners = {{near, near}, {tableWidth - far, near}, {near, tableHeight - far}, {tableWidth - far, tableHeight - far}};
        for (int i = 0; i < 4; i++) {
            rivets.get(i).setCenterX(corners[i][0]);
            rivets.get(i).setCenterY(corners[i][1]);
        }
        double[] columnX = wantPortrait ? PORTRAIT_COLUMN_X : COLUMN_X;
        for (int i = 0; i < heads.size(); i++) at(heads.get(i), columnX[i], wantPortrait ? 18 : 16);
        at(divider, wantPortrait ? 16 : 14, wantPortrait ? 46 : 44);
        size(divider, wantPortrait ? 560 : 816, 1);
        at(backButton, wantPortrait ? 436 : 724, wantPortrait ? 838 : 552);
        refresh();
    }

    private static String symbol(Difficulty value) {
        return switch (value) {
            case EASY -> "◆";
            case NORMAL -> "●";
            case HARD -> "▲";
        };
    }

    private Button chip(Button chip) {
        chip.getStyleClass().add("scoreboard-chip");
        chip.setFocusTraversable(false);
        size(chip, 92, 32);
        chips.add(chip);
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
