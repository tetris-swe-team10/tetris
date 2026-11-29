package com.team10.tetris.ui;

import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.score.GameRecord;
import com.team10.tetris.score.ScoreboardManager;

import java.io.IOException;
import java.util.List;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * 게임 종료 화면(V13 2-1·2-2). 1180×750 시안 좌표대로 배치한다.
 * 왼쪽에 끝난 보드, 가운데에 결과·이름 입력·버튼, 오른쪽에 순위표가 있다.
 * 결과 확인 → (순위에 들면) 이름 입력 → 순위 강조 표시 순서로 내용이 바뀐다.
 */
public class GameOverView extends BorderPane {

    private static final int MAX_NAME_LENGTH = 10;

    private final ScoreboardManager manager;

    private final Label headlineLabel = new Label("수고했어요!");
    private final Label descriptionLabel = new Label("이번 판의 기록을 확인해 보세요.");
    private final Label scoreLabel = new Label();
    private final Label linesLabel = new Label();
    private final Label bestLabel = new Label();
    private final Label modeChip = new Label();
    private final Label difficultyChip = new Label();
    private final Label tableCaption = new Label();
    private final Pane scoreboard;
    private final Pane rows = new Pane();
    private final Canvas boardCanvas = new Canvas(320, 640);
    private final CanvasBoardRenderer renderer = new CanvasBoardRenderer();

    private final Pane nameEntry;
    private final TextField nameField = new TextField();
    private final Button saveButton = new Button("저장");
    private final Button restartButton = new Button("다시 시작");
    private final Button menuButton = new Button("시작 화면으로");
    private final List<Button> actionButtons = List.of(restartButton, menuButton);
    private final Label hint = new Label();
    private int focusedActionIndex;

    private Runnable onRestart = () -> {};
    private Runnable onMainMenu = () -> {};

    private int score;
    private int clearedLines;
    private GameConfig config = GameConfig.DEFAULT;
    private boolean entryOpen;
    private boolean ranked;

    public GameOverView(ScoreboardManager manager) {
        AppFonts.apply(this);
        this.manager = manager;
        getStyleClass().add("game-screen");
        getStylesheets().add(java.util.Objects.requireNonNull(
                GameOverView.class.getResource("/com/team10/tetris/game-result.css")).toExternalForm());

        Region sky = new Region();
        sky.getStyleClass().add("game-sky");
        sky.setEffect(new javafx.scene.effect.GaussianBlur(5));
        sky.setCache(true);
        Region wall = new Region();
        wall.getStyleClass().add("game-wall");
        wall.setEffect(new javafx.scene.effect.GaussianBlur(5));
        wall.setCache(true);
        Region dim = new Region();
        dim.getStyleClass().add("game-dim");

        // 끝난 보드와 「블록이 성벽을 넘었습니다」 띠
        Region frame = new Region();
        frame.getStyleClass().add("v13-board-frame");
        frame.setPrefSize(344, 664);
        frame.relocate(60, 40);
        frame.setMouseTransparent(true);
        boardCanvas.relocate(72, 52);
        Pane topped = new Pane();
        topped.getStyleClass().add("v13-topped");
        topped.setPrefSize(320, 70);
        topped.setMinSize(320, 70);
        topped.setMaxSize(320, 70);
        topped.relocate(72, 352);
        Label toppedText = text("블록이 성벽을 넘었습니다", "v13-head", 0, 12);
        toppedText.getStyleClass().add("fs-14");
        toppedText.setPrefWidth(320);
        toppedText.setAlignment(Pos.CENTER);
        Label toppedSub = text("TOPPED OUT", "v13-cap", 0, 40);
        toppedSub.getStyleClass().add("fs-11");
        toppedSub.setPrefWidth(320);
        toppedSub.setAlignment(Pos.CENTER);
        topped.getChildren().addAll(toppedText, toppedSub);
        topped.setMouseTransparent(true);

        Label eyebrow = text("GAME OVER  /  결과", "v13-cap", 440, 46);
        eyebrow.getStyleClass().add("fs-12");
        Label title = text("게임 종료", "v13-modal-title", 432, 52);
        title.getStyleClass().add("fs-104");
        headlineLabel.getStyleClass().add("v13-head");
        headlineLabel.relocate(440, 176);
        descriptionLabel.getStyleClass().add("v13-dim");
        descriptionLabel.relocate(440, 212);

        scoreLabel.getStyleClass().add("v13-num-big");
        scoreLabel.getStyleClass().add("fs-60");
        scoreLabel.relocate(20, 32);
        modeChip.getStyleClass().addAll("v13-chip", "v13-chip-on");
        difficultyChip.getStyleClass().add("v13-chip");
        for (Label chip : new Label[] {modeChip, difficultyChip}) {
            chip.setPrefHeight(26);
            chip.setMinHeight(26);
            chip.setAlignment(Pos.CENTER);
        }
        modeChip.relocate(20, 108);
        difficultyChip.relocate(116, 108);
        Pane finalCard = panel(440, 246, 320, 150, text("FINAL SCORE", "v13-cap", 20, 16),
                scoreLabel, modeChip, difficultyChip);

        linesLabel.getStyleClass().add("v13-num-mid");
        linesLabel.relocate(18, 30);
        Pane linesCard = panel(440, 412, 152, 96, text("지운 줄", "v13-sub", 18, 14), linesLabel);
        bestLabel.getStyleClass().add("v13-num-mid");
        bestLabel.getStyleClass().add("fs-30");
        bestLabel.relocate(18, 38);
        Pane bestCard = panel(608, 412, 152, 96, text("최고 점수", "v13-sub", 18, 14), bestLabel);

        nameField.getStyleClass().add("v13-input");
        nameField.setStyle("-fx-font-family: '" + AppFonts.NUMERIC_FAMILY + "';");
        nameField.setPromptText("이름");
        nameField.setPrefSize(190, 44);
        nameField.relocate(20, 36);
        nameField.textProperty().addListener((observable, oldText, newText) -> {
            if (newText.length() > MAX_NAME_LENGTH) nameField.setText(newText.substring(0, MAX_NAME_LENGTH));
        });
        saveButton.getStyleClass().addAll("v13-modal-button", "v13-modal-selected");
        saveButton.setFocusTraversable(false);
        saveButton.setPrefSize(78, 44);
        saveButton.relocate(222, 36);
        saveButton.disableProperty().bind(nameField.textProperty().isEmpty());
        saveButton.setOnAction(event -> saveRecord());
        nameField.setOnAction(event -> { if (!saveButton.isDisabled()) saveRecord(); });
        Label maxLabel = text("최대 " + MAX_NAME_LENGTH + "자", "v13-dim", 0, 14);
        maxLabel.getStyleClass().add("fs-11");
        maxLabel.setPrefWidth(300);
        maxLabel.setAlignment(Pos.CENTER_RIGHT);
        nameEntry = panel(440, 524, 320, 100, text("이름", "v13-sub", 20, 14), maxLabel,
                nameField, saveButton);

        for (Button button : actionButtons) {
            button.getStyleClass().add("v13-modal-button");
            button.setFocusTraversable(true);
        }
        restartButton.setOnAction(event -> onRestart.run());
        menuButton.setOnAction(event -> onMainMenu.run());
        for (int index = 0; index < actionButtons.size(); index++) {
            int buttonIndex = index;
            actionButtons.get(index).focusedProperty().addListener((observable, oldValue, focused) -> {
                if (focused) focusedActionIndex = buttonIndex;
                updateActionButtons();
            });
        }
        hint.getStyleClass().addAll("v13-modal-hint", "fs-11");
        hint.setPrefWidth(320);
        hint.setAlignment(Pos.CENTER);
        hint.setWrapText(true);

        scoreboard = panel(780, 40, 340, 664, text("SCOREBOARD", "v13-cap", 20, 16), tableCaption,
                text("순위", "v13-sub", 20, 74), text("이름", "v13-sub", 74, 74),
                text("점수", "v13-sub", 196, 74), text("줄", "v13-sub", 292, 74), rows);
        tableCaption.getStyleClass().add("v13-dim");
        tableCaption.relocate(20, 40);

        DesignStage stage = new DesignStage(1180, 750);
        stage.fullBleed(sky);
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(frame, boardCanvas, topped, eyebrow, title, headlineLabel, descriptionLabel, finalCard, linesCard,
                bestCard, nameEntry, restartButton, menuButton, hint, scoreboard);
        applyV13Fonts(stage);
        setCenter(stage);
        installKeyboardNavigation();
        layoutActions(false);
    }

    // ---------------------------------------------------------------
    // 외부 연결 지점
    // ---------------------------------------------------------------

    public void setOnRestart(Runnable callback) {
        onRestart = callback != null ? callback : () -> {};
    }

    public void setOnMainMenu(Runnable callback) {
        onMainMenu = callback != null ? callback : () -> {};
    }

    /**
     * 게임이 끝났을 때 호출해 결과를 표시한다.
     * 점수가 순위에 들면 이름 입력을 요청하고, 아니면 순위표를 바로 보여준다.
     */
    public void showResult(int score, int clearedLines) {
        showResult(score, clearedLines, GameConfig.DEFAULT);
    }

    public void showResult(int score, int clearedLines, GameConfig config) {
        showResult(score, clearedLines, config, null);
    }

    /** {@code finalBoard}는 끝난 보드 그림이다. 없으면 빈 보드를 보여 준다. */
    public void showResult(int score, int clearedLines, GameConfig config, GameSnapshot finalBoard) {
        this.config = config;
        this.score = Math.max(0, score);
        this.clearedLines = Math.max(0, clearedLines);
        ranked = false;
        updateHeadlineColor();

        headlineLabel.setText("수고했어요!");
        descriptionLabel.setText("이번 판의 기록을 확인해 보세요.");
        modeChip.setText(config.mode() + " 모드");
        difficultyChip.setText(config.difficulty().toString().toUpperCase());
        modeChip.setPrefWidth(88);
        difficultyChip.setPrefWidth(84);
        tableCaption.setText(config.mode() + " 모드 · " + config.difficulty().toString().toUpperCase() + " · 상위 10");
        scoreLabel.setText(String.format("%06d", this.score));
        linesLabel.setText(String.format("%02d", this.clearedLines));
        if (finalBoard != null) renderer.drawBoard(boardCanvas, finalBoard);

        boolean canRegister;
        try {
            canRegister = manager.isHighScore(this.score, config.mode(), config.difficulty());
            bestLabel.setText(String.format("%06d", manager.getHighScore(config.mode(), config.difficulty())));
        } catch (IOException exception) {
            // 순위를 판단할 수 없으므로 저장 기회를 남기고, 저장 시 다시 읽어 순위를 확인한다
            canRegister = this.score > 0;
            bestLabel.setText("-");
            descriptionLabel.setText("기록 파일을 읽지 못했습니다. 이름을 입력해 저장을 다시 시도할 수 있습니다.");
        }

        showScoreboard(ScoreboardManager.UNRANKED);
        layoutActions(canRegister);
        if (canRegister) {
            nameField.clear();
            Platform.runLater(nameField::requestFocus);
        } else {
            focusActionButton(0);
        }
    }

    private void updateHeadlineColor() {
        headlineLabel.setStyle("-fx-font-family: '" + AppFonts.HEADING_FAMILY + "';"
                + (ranked ? " -fx-text-fill: #e0b060;" : ""));
    }

    // ---------------------------------------------------------------
    // 배치와 키보드
    // ---------------------------------------------------------------

    /** 이름 입력이 있으면 버튼이 아래로 내려가 작아지고, 없으면 크게 가운데 아래에 놓인다. */
    private void layoutActions(boolean withEntry) {
        entryOpen = withEntry;
        nameEntry.setVisible(withEntry);
        if (withEntry) {
            place(restartButton, 440, 640, 152, 48);
            place(menuButton, 608, 640, 152, 48);
            hint.setText("저장하면 ‘이번 기록이 스코어보드에 등록되었습니다.’ 안내가 나와요");
            hint.relocate(440, 700);
        } else {
            place(restartButton, 440, 552, 320, 56);
            place(menuButton, 440, 622, 320, 56);
            hint.setText("Enter 다시 시작 · ESC 시작 화면");
            hint.relocate(440, 690);
        }
        updateActionButtons();
    }

    private static void place(Button button, double x, double y, double width, double height) {
        button.setPrefSize(width, height);
        button.setMinSize(width, height);
        button.setMaxSize(width, height);
        button.relocate(x, y);
    }

    private void installKeyboardNavigation() {
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode key = event.getCode();
            boolean nameEntryFocused = entryOpen && (nameField.isFocused() || saveButton.isFocused());

            if (nameEntryFocused) {
                if (key == KeyCode.DOWN) {
                    focusActionButton(0);
                    event.consume();
                }
                return;
            }

            if (key == KeyCode.LEFT || key == KeyCode.UP || key == KeyCode.A || key == KeyCode.W) {
                focusActionButton(focusedActionIndex - 1);
            } else if (key == KeyCode.RIGHT || key == KeyCode.DOWN || key == KeyCode.D || key == KeyCode.S) {
                focusActionButton(focusedActionIndex + 1);
            } else if (key == KeyCode.ENTER || key == KeyCode.SPACE) {
                actionButtons.get(focusedActionIndex).fire();
            } else if (key == KeyCode.ESCAPE) {
                onMainMenu.run();
            } else {
                return;
            }
            event.consume();
        });
    }

    private void focusActionButton(int index) {
        focusedActionIndex = Math.floorMod(index, actionButtons.size());
        updateActionButtons();
        Platform.runLater(actionButtons.get(focusedActionIndex)::requestFocus);
    }

    /** 선택된 버튼은 붉은 바탕에 ▶ 표시, 나머지는 어두운 바탕. 이름을 입력하는 동안에는 아무것도 선택하지 않는다. */
    private void updateActionButtons() {
        for (int index = 0; index < actionButtons.size(); index++) {
            Button button = actionButtons.get(index);
            boolean selected = !entryOpen && index == focusedActionIndex;
            button.getStyleClass().remove("v13-modal-selected");
            if (selected) button.getStyleClass().add("v13-modal-selected");
            String name = index == 0 ? "다시 시작" : "시작 화면으로";
            button.setText(selected ? "▶ " + name : name);
        }
    }

    // ---------------------------------------------------------------
    // 저장과 순위표
    // ---------------------------------------------------------------

    private void saveRecord() {
        String playerName = nameField.getText().trim();
        if (playerName.isEmpty()) return;

        int rank;
        try {
            rank = manager.saveAndGetRank(playerName, score, clearedLines, config.mode(), config.difficulty());
        } catch (IOException exception) {
            descriptionLabel.setText("기록을 저장하지 못했습니다. 저장을 다시 눌러 재시도할 수 있습니다.");
            return;
        }

        layoutActions(false);
        if (rank != ScoreboardManager.UNRANKED) {
            ranked = true;
            updateHeadlineColor();
            headlineLabel.setText(rank + "위에 올랐어요!");
            descriptionLabel.setText("이번 기록이 스코어보드에 등록되었습니다.");
        }
        showScoreboard(rank);
        focusActionButton(0);
    }

    private void showScoreboard(int highlightRank) {
        rows.getChildren().clear();
        List<GameRecord> records;
        try {
            records = manager.getTopRecords(config.mode(), config.difficulty(), ScoreboardManager.MAX_RECORDS);
        } catch (IOException exception) {
            rows.getChildren().add(text("기록을 불러오지 못했습니다.", "v13-dim", 20, 100));
            return;
        }
        if (records.isEmpty()) {
            rows.getChildren().add(text("아직 게임 기록이 없습니다.", "v13-dim", 20, 100));
            return;
        }
        for (int index = 0; index < records.size(); index++) {
            rows.getChildren().add(row(index + 1, records.get(index), index + 1 == highlightRank));
        }
    }

    private Node row(int rank, GameRecord record, boolean highlighted) {
        Pane row = new Pane();
        row.getStyleClass().add(highlighted ? "v13-row-new" : rank % 2 == 1 ? "v13-row-dark" : "v13-row");
        row.setPrefSize(316, 48);
        row.setMinSize(316, 48);
        row.setMaxSize(316, 48);
        row.relocate(12, 96 + 54 * (rank - 1));
        row.getChildren().addAll(cell(String.valueOf(rank), 12, rank <= 3 ? "#e0b060" : "#f2e6d0", 20),
                cell(record.playerName(), 62, "#f2e6d0", 15),
                cell(String.format("%06d", record.score()), 184, "#f2e6d0", 17),
                cell(String.valueOf(record.clearedLines()), 280, "#b8a890", 14));
        if (highlighted) {
            Label chip = new Label("NEW");
            chip.getStyleClass().addAll("v13-chip", "v13-chip-on");
            chip.setPrefSize(44, 22);
            chip.setAlignment(Pos.CENTER);
            chip.relocate(130, 13);
            row.getChildren().add(chip);
        }
        applyV13Fonts(row);
        return row;
    }

    private static Label cell(String text, double x, String color, int size) {
        Label label = new Label(text);
        label.getStyleClass().add("v13-cap");
        label.getStyleClass().add("fs-" + size);
        label.setStyle("-fx-text-fill: " + color + ";");
        label.setPrefHeight(48);
        label.setAlignment(Pos.CENTER_LEFT);
        label.relocate(x, 0);
        return label;
    }

    private static void applyV13Fonts(Node root) {
        String family = null;
        if (root instanceof javafx.scene.control.Labeled labeled) {
            var classes = labeled.getStyleClass();
            if (classes.contains("v13-title") || classes.contains("settings-title") || classes.contains("p2p-result-title")) family = AppFonts.TITLE_FAMILY;
            else if (classes.contains("v13-modal-title") || classes.contains("v13-modal-title-small")) family = AppFonts.TITLE_FAMILY;
            else if (classes.contains("v13-cap") || classes.contains("v13-num-big") || classes.contains("v13-num-mid")
                    || classes.contains("v13-status") || classes.contains("v13-modal-eyebrow") || classes.contains("settings-eyebrow")
                    || classes.contains("v13-modal-num")) family = AppFonts.NUMERIC_FAMILY;
            else if (classes.contains("v13-head") || classes.contains("v13-sub") || classes.contains("v13-button")
                    || classes.contains("v13-penalty") || classes.contains("v13-modal-button") || classes.contains("achievement-head")
                    || classes.contains("achievement-name") || classes.contains("p2p-result-name")
                    || classes.contains("v13-chip") || classes.contains("settings-section-title") || classes.contains("primary-button")
                    || classes.contains("secondary-button") || classes.contains("danger-button") || classes.contains("switch-button")
                    || classes.contains("v13-seg")) family = AppFonts.HEADING_FAMILY;
            if (family != null) labeled.setStyle("-fx-font-family: '" + family + "'; " + labeled.getStyle());
        }
        if (root instanceof javafx.scene.Parent parent)
            for (Node child : parent.getChildrenUnmodifiable()) applyV13Fonts(child);
    }

    static Label text(String value, String styleClass, double x, double y) {
        Label label = new Label(value);
        label.getStyleClass().add(styleClass);
        label.relocate(x, y);
        return label;
    }

    /** V13 카드: 어두운 판 · 테두리 · 윗선 · 네 귀퉁이 못. 좌표는 카드 왼쪽 위 기준이다. */
    static Pane panel(double x, double y, double width, double height, Node... children) {
        Pane panel = new Pane();
        panel.getStyleClass().add("v13-panel");
        panel.setPrefSize(width, height);
        panel.setMinSize(width, height);
        panel.setMaxSize(width, height);
        panel.relocate(x, y);
        Region highlight = new Region();
        highlight.getStyleClass().add("v13-highlight");
        highlight.setPrefSize(width - 4, 1);
        highlight.setMinSize(width - 4, 1);
        highlight.setMaxSize(width - 4, 1);
        highlight.relocate(2, 2);
        panel.getChildren().add(highlight);
        double[][] rivets = {{6, 6}, {width - 10, 6}, {6, height - 10}, {width - 10, height - 10}};
        for (double[] at : rivets) {
            Region rivet = new Region();
            rivet.getStyleClass().add("v13-rivet");
            rivet.setPrefSize(4, 4);
            rivet.setMinSize(4, 4);
            rivet.setMaxSize(4, 4);
            rivet.relocate(at[0], at[1]);
            panel.getChildren().add(rivet);
        }
        panel.getChildren().addAll(children);
        return panel;
    }
}
