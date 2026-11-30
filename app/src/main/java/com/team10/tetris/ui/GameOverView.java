package com.team10.tetris.ui;

import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.settings.DisplayMode;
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

/** Final v2 U result, record entry and leaderboard for both solo modes. */
public class GameOverView extends BorderPane {

    private static final int MAX_NAME_LENGTH = 10;

    private final ScoreboardManager manager;

    private final Label descriptionLabel = new Label("이번 판의 기록을 확인해 보세요.");
    private final Label scoreLabel = new Label();
    private final Label linesLabel = new Label();
    private final Label bestLabel = new Label();
    private final Label rankLabel = new Label("-");
    private final Label timeLabel = new Label("00:00");
    private final Pane timeCard;
    private final Label modeChip = new Label();
    private final Label difficultyChip = new Label();
    private final Label tableCaption = new Label();
    private final Pane scoreboard;
    private final Pane rows = new Pane();
    private final DesignStage stage = new DesignStage();
    private final GiantApproach backdrop = new GiantApproach();
    private final DisplayMode displayMode;
    private Region frame;
    private Pane topped, finalCard, linesCard, bestCard;
    private Label eyebrow, title, maxLabel, finalCap, linesCap, bestCap, nameCap, scoreCap;
    private GameSnapshot finalBoard;
    private final List<Label> heads = new java.util.ArrayList<>();
    private final List<Label> secondHeads = new java.util.ArrayList<>();
    private boolean portrait, laidOut, saved;
    private int lastHighlight = ScoreboardManager.UNRANKED;
    private final Canvas boardCanvas = new Canvas(320, 640);
    private final CanvasBoardRenderer renderer = new CanvasBoardRenderer(true);

    private final Pane nameEntry;
    private final TextField nameField = new TextField();
    private final Button saveButton = new Button("저장");
    private final Button restartButton = new Button("다시 시작");
    private final Button menuButton = new Button("시작 화면으로");
    private final Button quitButton = new Button("게임 종료");
    private final List<Button> actionButtons = List.of(restartButton, menuButton, quitButton);
    private Runnable onQuit = () -> {};
    private int focusedActionIndex;

    private Runnable onRestart = () -> {};
    private Runnable onMainMenu = () -> {};

    private int score;
    private int clearedLines;
    private GameConfig config = GameConfig.DEFAULT;
    private boolean entryOpen;

    public GameOverView(ScoreboardManager manager) {
        this(manager, null, null);
    }

    public GameOverView(ScoreboardManager manager, DisplayMode displayMode, com.team10.tetris.shop.Skin skin) {
        this.displayMode = displayMode;
        AppFonts.apply(this);
        this.manager = manager;
        getStyleClass().add("game-screen");
        getStylesheets().add(java.util.Objects.requireNonNull(
                GameOverView.class.getResource("/com/team10/tetris/game-screen.css")).toExternalForm());

        Region artwork = new Region();
        if (skin != null) com.team10.tetris.shop.SkinArtwork.apply(artwork, skin);
        artwork.setOpacity(.55);
        backdrop.install(stage, artwork);
        backdrop.update(1);
        stage.getStyleClass().add("solo-result");

        // 끝난 보드와 「블록이 성벽을 넘었습니다」 띠
        frame = new Region();
        frame.getStyleClass().add("v13-board-frame");
        frame.setPrefSize(344, 664);
        frame.relocate(60, 40);
        frame.setMouseTransparent(true);
        boardCanvas.relocate(72, 52);
        topped = new Pane();
        topped.getStyleClass().add("v13-topped");
        topped.setPrefSize(320, 70);
        topped.setMinSize(320, 70);
        topped.setMaxSize(320, 70);
        topped.relocate(72, 352);
        Label toppedText = GameView.text("블록이 성벽을 넘었습니다", "v13-head", 0, 12);
        toppedText.getStyleClass().add("fs-14");
        toppedText.setPrefWidth(320);
        toppedText.setAlignment(Pos.CENTER);
        Label toppedSub = GameView.text("TOPPED OUT", "v13-cap", 0, 40);
        toppedSub.getStyleClass().add("fs-11");
        toppedSub.setPrefWidth(320);
        toppedSub.setAlignment(Pos.CENTER);
        topped.getChildren().addAll(toppedText, toppedSub);
        topped.setMouseTransparent(true);

        eyebrow = GameView.text("GAME OVER  /  결과", "v13-cap", 440, 46);
        eyebrow.getStyleClass().add("fs-12");
        title = GameView.text("게임 종료", "v13-modal-title", 432, 52);
        title.getStyleClass().add("solo-result-title");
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
        finalCap = GameView.text("FINAL SCORE", "v13-cap", 20, 16);
        finalCard = GameView.panel(440, 246, 320, 150, finalCap, scoreLabel, modeChip, difficultyChip);

        linesLabel.getStyleClass().addAll("v13-num-mid", "fs-20");
        linesLabel.relocate(12, 33);
        linesCap = GameView.text("지운 줄", "v13-sub", 12, 12);
        linesCard = GameView.panel(440, 412, 152, 96, linesCap, linesLabel);
        bestLabel.getStyleClass().add("v13-num-mid");
        bestLabel.getStyleClass().add("fs-30");
        bestLabel.relocate(18, 38);
        bestCap = GameView.text("예상 순위", "v13-sub", 16, 12);
        rankLabel.getStyleClass().add("v13-head");
        rankLabel.relocate(16, 36);
        bestLabel.getStyleClass().setAll("v13-dim");
        bestLabel.setAlignment(Pos.CENTER_RIGHT);
        bestCard = GameView.panel(608, 412, 152, 96, bestCap, rankLabel, bestLabel);
        timeLabel.setId("result-play-time");
        timeLabel.getStyleClass().addAll("v13-num-mid", "fs-20");
        timeLabel.relocate(12, 33);
        timeCard = GameView.panel(0, 0, 100, 76,
                GameView.text("플레이 타임", "v13-sub", 12, 12), timeLabel);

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
        saveButton.disableProperty().bind(nameField.textProperty().isEmpty().or(nameField.disableProperty()));
        saveButton.setOnAction(event -> saveRecord());
        nameField.setOnAction(event -> { if (!saveButton.isDisabled()) saveRecord(); });
        maxLabel = GameView.text("최대 " + MAX_NAME_LENGTH + "자", "v13-dim", 0, 14);
        maxLabel.getStyleClass().add("fs-11");
        maxLabel.setPrefWidth(300);
        maxLabel.setAlignment(Pos.CENTER_RIGHT);
        nameCap = GameView.text("이름", "v13-sub", 20, 14);
        nameEntry = GameView.panel(440, 524, 320, 100, nameCap, maxLabel, nameField, saveButton);

        for (Button button : actionButtons) {
            button.getStyleClass().add("v13-modal-button");
            button.setFocusTraversable(true);
        }
        restartButton.setOnAction(event -> onRestart.run());
        menuButton.setOnAction(event -> onMainMenu.run());
        quitButton.setOnAction(event -> onQuit.run());
        for (int index = 0; index < actionButtons.size(); index++) {
            int buttonIndex = index;
            actionButtons.get(index).focusedProperty().addListener((observable, oldValue, focused) -> {
                if (focused) focusedActionIndex = buttonIndex;
                updateActionButtons();
            });
        }
        scoreCap = GameView.text("SCOREBOARD", "v13-cap", 20, 16);
        for (String head : new String[] {"순위", "이름", "점수", "줄"}) heads.add(GameView.text(head, "v13-sub", 20, 74));
        scoreboard = GameView.panel(780, 40, 340, 664, scoreCap, tableCaption,
                heads.get(0), heads.get(1), heads.get(2), heads.get(3), rows);
        for (Label head : heads) {
            Label other = GameView.text(head.getText(), "v13-sub", 0, 0);
            secondHeads.add(other);
            scoreboard.getChildren().add(other);
        }
        tableCaption.getStyleClass().add("v13-dim");
        tableCaption.relocate(20, 40);

        stage.layer(frame, boardCanvas, topped, eyebrow, title, descriptionLabel, finalCard, linesCard,
                timeCard, bestCard, nameEntry, restartButton, menuButton, quitButton, scoreboard);
        GameView.applyV13Fonts(stage);
        setCenter(stage);
        installKeyboardNavigation();
        applyLayout(displayMode == DisplayMode.PORTRAIT);
        // 창 모양이 바뀌면(가로↔세로) 배치도 바꾼다.
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) ->
                applyLayout(getWidth() > 0 && getWidth() < getHeight());
        if (displayMode == null) {
            widthProperty().addListener(reshape);
            heightProperty().addListener(reshape);
        }
    }

    // ---------------------------------------------------------------
    // Final v2 U 가로·전체 화면·세로 배치
    // ---------------------------------------------------------------

    private void applyLayout(boolean wantPortrait) {
        if (laidOut && portrait == wantPortrait) return;
        laidOut = true;
        portrait = wantPortrait;
        boolean fullscreen = displayMode == DisplayMode.FULL_SCREEN;
        double width = SoloHud.width(portrait, fullscreen), height = SoloHud.height(portrait);
        stage.setDesignSize(width, height);
        backdrop.fit(width, height, portrait, fullscreen ? SoloHud.FULLSCREEN_WIDTH - 960 : 0);
        if (wantPortrait) layoutPortrait(); else layoutLandscape();
        showScoreboard(lastHighlight);
        layoutActions(entryOpen);
    }

    /** 판의 크기를 바꾸고 하이라이트 선·리벳(앞의 5개 조각)을 다시 놓는다. */
    private static void fit(Pane panel, double x, double y, double width, double height) {
        panel.relocate(x, y);
        panel.setPrefSize(width, height);
        panel.setMinSize(width, height);
        panel.setMaxSize(width, height);
        Region highlight = (Region) panel.getChildren().get(0);
        highlight.setPrefSize(width - 4, 1);
        highlight.setMinSize(width - 4, 1);
        highlight.setMaxSize(width - 4, 1);
        double[][] rivets = {{6, 6}, {width - 10, 6}, {6, height - 10}, {width - 10, height - 10}};
        for (int i = 0; i < 4; i++) panel.getChildren().get(1 + i).relocate(rivets[i][0], rivets[i][1]);
    }

    private double centerOffset() {
        return displayMode == DisplayMode.FULL_SCREEN ? (SoloHud.FULLSCREEN_WIDTH - 960) / 2 : 0;
    }

    private void layoutLandscape() {
        double offset = centerOffset(), x = 274 + offset;
        layoutBoard(40 + offset, 30, 216, 208);
        layoutHeader(x, 30, 310);
        layoutScore(x, 150, 300);
        layoutStat(linesCard, 40 + offset, 460, 104);
        layoutStat(timeCard, 152 + offset, 460, 104);
        layoutRank(x, 312, 300);
        layoutName(x, 400, 300);
        fit(scoreboard, 598 + offset, 30, 322, 580);
        layoutTableHeads();
    }

    private void layoutPortrait() {
        layoutBoard(24, 140, 179, 171);
        layoutHeader(24, 20, 592);
        layoutScore(215, 140, 401);
        layoutRank(215, 302, 200);
        layoutStat(linesCard, 423, 302, 92);
        layoutStat(timeCard, 523, 302, 92);
        layoutName(215, 390, 401);
        fit(scoreboard, 24, 576, 592, 304);
        layoutTableHeads();
    }

    private void layoutBoard(double x, double y, double width, double interiorWidth) {
        double border = (width - interiorWidth) / 2;
        SoloHud.fixedSize(frame, width, interiorWidth * 2 + border * 2);
        frame.relocate(x, y);
        boardCanvas.setWidth(interiorWidth);
        boardCanvas.setHeight(interiorWidth * 2);
        boardCanvas.relocate(x + border, y + border);
        SoloHud.fixedSize(topped, width, 58);
        topped.relocate(x, y + (interiorWidth * 2 + 2 * border - 58) / 2);
        for (Node child : topped.getChildren()) ((Label) child).setPrefWidth(width);
        drawFinalBoard();
    }

    private void drawFinalBoard() {
        if (finalBoard != null) renderer.drawBoard(boardCanvas, finalBoard);
        else boardCanvas.getGraphicsContext2D().clearRect(0, 0, boardCanvas.getWidth(), boardCanvas.getHeight());
    }

    private void layoutHeader(double x, double y, double width) {
        eyebrow.relocate(x, y);
        title.relocate(x, y + 16);
        descriptionLabel.relocate(x, y + 91);
        descriptionLabel.setPrefWidth(width);
        descriptionLabel.setWrapText(true);
    }

    private void layoutScore(double x, double y, double width) {
        fit(finalCard, x, y, width, 150);
    }

    private void layoutStat(Pane card, double x, double y, double width) {
        fit(card, x, y, width, 76);
    }

    private void layoutRank(double x, double y, double width) {
        fit(bestCard, x, y, width, 76);
        bestLabel.setPrefWidth(width - 66);
        bestLabel.relocate(54, 36);
    }

    private void layoutName(double x, double y, double width) {
        fit(nameEntry, x, y, width, 96);
        maxLabel.setPrefWidth(width - 16);
        nameField.setPrefSize(width - 100, 40);
        nameField.relocate(16, 40);
        saveButton.setPrefSize(62, 40);
        saveButton.relocate(width - 78, 40);
    }

    private void layoutTableHeads() {
        title.setVisible(true);
        scoreCap.relocate(20, 16);
        tableCaption.relocate(20, 40);
        double[] offsets = portrait ? new double[] {16, 54, 159, 227} : new double[] {20, 60, 183, 263};
        for (int i = 0; i < heads.size(); i++) heads.get(i).relocate(offsets[i], 77);
        for (int i = 0; i < secondHeads.size(); i++) {
            secondHeads.get(i).setVisible(portrait);
            secondHeads.get(i).relocate(286 + offsets[i], 77);
        }
    }

    public void setOnRestart(Runnable callback) {
        onRestart = callback != null ? callback : () -> {};
    }

    public void setOnMainMenu(Runnable callback) {
        onMainMenu = callback != null ? callback : () -> {};
    }

    public void setOnQuit(Runnable callback) { onQuit = callback != null ? callback : () -> {}; }

    boolean portrait() { return portrait; }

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
        showResult(score, clearedLines, config, finalBoard, 0);
    }

    public void showResult(int score, int clearedLines, GameConfig config, GameSnapshot finalBoard, long playTimeMs) {
        this.config = config;
        this.finalBoard = finalBoard;
        long seconds = playTimeMs / 1000;
        timeLabel.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
        saved = false;
        nameField.setDisable(false);
        nameField.clear();
        saveButton.setText("저장");
        maxLabel.setText("최대 " + MAX_NAME_LENGTH + "자");
        this.score = Math.max(0, score);
        this.clearedLines = Math.max(0, clearedLines);
        bestCap.setText("예상 순위");
        rankLabel.setText("-");
        descriptionLabel.setText("이번 판의 기록을 확인해 보세요.");
        modeChip.setText(config.mode() + " 모드");
        difficultyChip.setText(config.difficulty().toString().toUpperCase());
        modeChip.setPrefWidth(88);
        difficultyChip.setPrefWidth(84);
        tableCaption.setText(config.mode() + " 모드 · " + config.difficulty().toString().toUpperCase());
        scoreLabel.setText(String.format("%06d", this.score));
        linesLabel.setText(String.format("%02d", this.clearedLines));
        drawFinalBoard();
        topped.setVisible(finalBoard != null);
        backdrop.update(finalBoard == null ? 1 : GiantApproach.stageFor(finalBoard.dropIntervalMs()));

        boolean canRegister;
        try {
            canRegister = manager.isHighScore(this.score, config.mode(), config.difficulty());
            int best = manager.getHighScore(config.mode(), config.difficulty());
            bestLabel.setText(best == 0 ? "" : String.format("최고 %06d", best));
            if (canRegister) {
                long ahead = manager.getTopRecords(config.mode(), config.difficulty(), ScoreboardManager.MAX_RECORDS)
                        .stream().filter(record -> record.score() > this.score).count();
                rankLabel.setText((ahead + 1) + "위");
            }
        } catch (IOException exception) {
            // 순위를 판단할 수 없으므로 저장 기회를 남기고, 저장 시 다시 읽어 순위를 확인한다
            canRegister = this.score > 0;
            bestLabel.setText("-");
            descriptionLabel.setText("기록 파일을 읽지 못했습니다. 이름을 입력해 저장을 다시 시도할 수 있습니다.");
        }

        showScoreboard(ScoreboardManager.UNRANKED);
        layoutActions(canRegister);
        if (canRegister) {
            Platform.runLater(nameField::requestFocus);
        } else {
            focusActionButton(0);
        }
    }

    private void layoutActions(boolean withEntry) {
        entryOpen = withEntry;
        nameEntry.setVisible(withEntry || saved);
        quitButton.setVisible(portrait);
        if (focusedActionIndex == 2 && !portrait) focusedActionIndex = 0;
        if (portrait) {
            place(restartButton, 24, 502, 190, 42);
            place(menuButton, 225, 502, 190, 42);
            place(quitButton, 426, 502, 190, 42);
        } else {
            double x = 274 + centerOffset();
            double y = withEntry || saved ? 508 : 405;
            place(restartButton, x, y, 144, 42);
            place(menuButton, x + 152, y, 148, 42);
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
        focusedActionIndex = Math.floorMod(index, portrait ? actionButtons.size() : 2);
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
            String name = switch (index) {
                case 0 -> "다시 시작";
                case 1 -> "시작 화면으로";
                default -> "게임 종료";
            };
            button.setText(selected ? "▶ " + name : name);
        }
    }

    // ---------------------------------------------------------------
    // 저장과 순위표
    // ---------------------------------------------------------------

    private void saveRecord() {
        if (saved) return;
        String playerName = nameField.getText().trim();
        if (playerName.isEmpty()) return;

        int rank;
        try {
            rank = manager.saveAndGetRank(playerName, score, clearedLines, config.mode(), config.difficulty());
        } catch (IOException exception) {
            descriptionLabel.setText("기록을 저장하지 못했습니다. 저장을 다시 눌러 재시도할 수 있습니다.");
            return;
        }

        saved = true;
        nameField.setDisable(true);
        saveButton.setText("저장됨");
        maxLabel.setText("✓ 저장 완료");
        layoutActions(false);
        if (rank != ScoreboardManager.UNRANKED) {
            bestCap.setText("내 순위");
            rankLabel.setText(rank + "위");
            descriptionLabel.setText(rank + "위에 올랐어요! 스코어보드에 등록되었습니다.");
        }
        showScoreboard(rank);
        focusActionButton(0);
    }

    private void showScoreboard(int highlightRank) {
        lastHighlight = highlightRank;
        rows.getChildren().clear();
        List<GameRecord> records;
        try {
            records = manager.getTopRecords(config.mode(), config.difficulty(), ScoreboardManager.MAX_RECORDS);
        } catch (IOException exception) {
            rows.getChildren().add(GameView.text("기록을 불러오지 못했습니다.", "v13-dim", 20, 100));
            return;
        }
        if (records.isEmpty()) {
            rows.getChildren().add(GameView.text("아직 게임 기록이 없습니다.", "v13-dim", 20, 100));
            return;
        }
        for (int index = 0; index < records.size(); index++) {
            rows.getChildren().add(row(index + 1, records.get(index), index + 1 == highlightRank));
        }
    }

    private Node row(int rank, GameRecord record, boolean highlighted) {
        Pane row = new Pane();
        row.getStyleClass().add(highlighted ? "v13-row-new" : rank % 2 == 1 ? "v13-row-dark" : "v13-row");
        double width = portrait ? 270 : 302, height = portrait ? 34 : 45;
        row.setPrefSize(width, height);
        row.setMinSize(width, height);
        row.setMaxSize(width, height);
        if (portrait) row.relocate(rank <= 5 ? 12 : 298, 100 + 37 * ((rank - 1) % 5));
        else row.relocate(10, 105 + 46 * (rank - 1));
        double[] x = portrait ? new double[] {6, 45, 148, 218} : new double[] {10, 52, 174, 254};
        Label name = cell(record.playerName(), x[1], "#f2e6d0", 15, height);
        double nameEnd = highlighted ? (portrait ? 105 : 122) : x[2];
        double nameWidth = nameEnd - x[1] - 4;
        name.setPrefWidth(nameWidth);
        name.setMaxWidth(nameWidth);
        name.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        name.setTooltip(new javafx.scene.control.Tooltip(record.playerName()));
        row.getChildren().addAll(cell(String.valueOf(rank), x[0], rank <= 3 ? "#e0b060" : "#f2e6d0", 20, height),
                name,
                cell(String.format("%06d", record.score()), x[2], "#f2e6d0", portrait ? 14 : 17, height),
                cell(String.valueOf(record.clearedLines()), x[3], "#b8a890", 14, height));
        if (highlighted) {
            Label chip = new Label("NEW");
            chip.getStyleClass().addAll("v13-chip", "v13-chip-on");
            chip.setPrefSize(portrait ? 35 : 44, 22);
            chip.setAlignment(Pos.CENTER);
            chip.relocate(portrait ? 105 : 122, portrait ? 6 : 11);
            row.getChildren().add(chip);
        }
        GameView.applyV13Fonts(row);
        return row;
    }

    private static Label cell(String text, double x, String color, int size, double height) {
        Label label = new Label(text);
        label.getStyleClass().add("v13-cap");
        label.getStyleClass().add("fs-" + size);
        label.setStyle("-fx-text-fill: " + color + ";");
        label.setPrefHeight(height);
        label.setAlignment(Pos.CENTER_LEFT);
        label.relocate(x, 0);
        return label;
    }
}
