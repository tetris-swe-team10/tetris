package com.team10.tetris.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameMode;
import com.team10.tetris.game.TetrominoType;
import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.DesignStage;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/** 게임 시작 전에 모드와 난이도를 고르는 화면. V12 Wall Siege A2 시안(960x640)을 창 크기에 맞춰 확대·축소한다. */
public final class ModeSelectionScreen extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private final List<GameMode> modes = List.of(GameMode.NORMAL, GameMode.ITEM);
    private final MenuSelectionModel selection = new MenuSelectionModel(2);
    private final List<Pane> cards = new ArrayList<>();
    private final List<Button> startButtons = new ArrayList<>();
    private final Map<Difficulty, Button> difficultyChips = new EnumMap<>(Difficulty.class);
    private final Map<Difficulty, Label> difficultyNotes = new EnumMap<>(Difficulty.class);
    private final BiConsumer<GameMode, Difficulty> onStart;
    private Difficulty difficulty;

    public ModeSelectionScreen(BiConsumer<GameMode, Difficulty> onStart, Runnable onScoreboard, Runnable onBack,
            Difficulty initialDifficulty) {
        AppFonts.apply(this);
        this.onStart = Objects.requireNonNull(onStart);
        this.difficulty = Objects.requireNonNull(initialDifficulty);
        Objects.requireNonNull(onScoreboard);
        Objects.requireNonNull(onBack);
        getStyleClass().add("mode-selection-screen");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/mode-selection.css")).toExternalForm());

        Label title = at(display(new Label("모드 선택"), "mode-title"), 56, 36);
        Label eyebrow = at(new Label("SELECT SESSION"), 58, 88);
        eyebrow.getStyleClass().add("mode-eyebrow");
        Label description = new Label("게임 규칙과 난이도를 고른 뒤 바로 시작할 수 있습니다.");
        description.getStyleClass().add("mode-description");
        description.setPrefWidth(404);
        description.setAlignment(Pos.TOP_RIGHT);
        at(description, 500, 56);

        Pane normal = createNormalCard();
        Pane item = createItemCard();
        cards.add(normal);
        cards.add(item);
        at(normal, 56, 124);
        at(item, 492, 124);

        Button records = footerButton("기록 보기", 56, onScoreboard);
        Button back = footerButton("시작 화면으로", 252, onBack);
        Label hint = new Label("← → 카드 이동  ·  ↑ ↓ 난이도  ·  Enter 시작  ·  Esc 뒤로");
        hint.getStyleClass().add("mode-hint");
        hint.setPrefWidth(404);
        hint.setAlignment(Pos.TOP_RIGHT);
        at(hint, 500, 568);

        Region wall = new Region();
        wall.getStyleClass().add("mode-wall");
        Region dim = new Region();
        dim.getStyleClass().add("mode-dim");
        DesignStage stage = new DesignStage();
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(title, eyebrow, description, normal, item, records, back, hint);
        setCenter(stage);

        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            KeyCode key = event.getCode();
            if (key == KeyCode.LEFT || key == KeyCode.A) selection.movePrevious();
            else if (key == KeyCode.RIGHT || key == KeyCode.D) selection.moveNext();
            else if (key == KeyCode.UP || key == KeyCode.W) moveDifficulty(-1);
            else if (key == KeyCode.DOWN || key == KeyCode.S) moveDifficulty(1);
            else if (key == KeyCode.ENTER || key == KeyCode.SPACE) startButtons.get(selection.selectedIndex()).fire();
            else if (key == KeyCode.ESCAPE) onBack.run();
            else return;
            updateSelection();
            event.consume();
        });
        updateSelection();
    }

    public void requestMenuFocus() { requestFocus(); }

    /** 지금 고른 난이도. */
    public Difficulty selectedDifficulty() { return difficulty; }

    private void moveDifficulty(int step) {
        Difficulty[] all = Difficulty.values();
        selectDifficulty(all[Math.floorMod(difficulty.ordinal() + step, all.length)]);
    }

    private void selectDifficulty(Difficulty value) {
        difficulty = value;
        updateSelection();
    }

    private Pane createNormalCard() {
        Pane card = baseCard("NORMAL MODE", 130, "일반 모드", "기본 규칙 · 난이도별 I 블록 확률");
        ImageView preview = new ImageView(new Image(Objects.requireNonNull(getClass().getResource(
                "/com/team10/tetris/wallsiege/preview-blocks.png")).toExternalForm()));
        preview.setFitWidth(72);
        preview.setFitHeight(48);
        at(preview, 310, 22);
        card.getChildren().add(preview);
        for (Difficulty value : Difficulty.values()) {
            double y = 148 + 50 * value.ordinal();
            Button chip = new Button(value.toString().toUpperCase());
            chip.getStyleClass().add("mode-chip");
            chip.setFocusTraversable(false);
            chip.setMinSize(104, 32);
            chip.setPrefSize(104, 32);
            chip.setMaxSize(104, 32);
            chip.setOnAction(event -> { selectDifficulty(value); requestFocus(); });
            at(chip, 22, y);
            Label note = new Label(difficultyNote(value));
            note.getStyleClass().add("mode-chip-note");
            at(note, 140, y + 6);
            difficultyChips.put(value, chip);
            difficultyNotes.put(value, note);
            card.getChildren().addAll(chip, note);
        }
        return addStart(card, "일반 모드 시작", GameMode.NORMAL);
    }

    private Pane createItemCard() {
        Pane card = baseCard("ITEM MODE", 110, "아이템 모드", "10줄마다 NEXT에 아이템 신호 표시");
        String[][] items = {{"E", "작은 폭탄"}, {"B", "암전"}, {"K", "회전 잠금"}, {"L", "줄 삭제"}, {"W", "무게추"}};
        for (int i = 0; i < items.length; i++) {
            double x = 22 + 74 * i;
            String path = "/com/team10/tetris/wallsiege/items/pictogram-" + items[i][0] + ".png";
            ImageView pictogram = new ImageView(new Image(Objects.requireNonNull(
                    getClass().getResource(path), path).toExternalForm()));
            pictogram.setFitWidth(28);
            pictogram.setFitHeight(28);
            pictogram.setPreserveRatio(true);
            var icon = new javafx.scene.layout.StackPane(pictogram);
            icon.getStyleClass().add("mode-item-icon");
            icon.setMinSize(42, 42);
            icon.setPrefSize(42, 42);
            icon.setMaxSize(42, 42);
            Label slot = new Label();
            slot.setGraphic(icon);
            slot.setAccessibleText(items[i][0] + " " + items[i][1]);
            slot.getStyleClass().add("mode-item-slot");
            slot.setMinSize(64, 84);
            slot.setPrefSize(64, 84);
            slot.setMaxSize(64, 84);
            slot.setAlignment(Pos.CENTER);
            at(slot, x, 146);
            Label name = new Label(items[i][1]);
            name.getStyleClass().add("mode-item-name");
            name.setPrefWidth(72);
            name.setAlignment(Pos.TOP_CENTER);
            at(name, x - 4, 236);
            card.getChildren().addAll(slot, name);
        }
        return addStart(card, "아이템 모드 시작", GameMode.ITEM);
    }

    private Pane baseCard(String chipText, double chipWidth, String titleText, String descriptionText) {
        Pane card = new Pane();
        card.getStyleClass().add("mode-card");
        card.setMinSize(412, 408);
        card.setPrefSize(412, 408);
        card.setMaxSize(412, 408);
        Region highlight = new Region();
        highlight.getStyleClass().add("mode-card-highlight");
        highlight.setMinSize(408, 1);
        highlight.setPrefSize(408, 1);
        highlight.setMaxSize(408, 1);
        card.getChildren().add(highlight);
        for (double[] corner : new double[][] {{8, 8}, {400, 8}, {8, 396}, {400, 396}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            card.getChildren().add(rivet);
        }
        Label tag = new Label(chipText);
        tag.getStyleClass().add("mode-tag");
        tag.setMinSize(chipWidth, 32);
        tag.setPrefSize(chipWidth, 32);
        tag.setMaxSize(chipWidth, 32);
        tag.setAlignment(Pos.CENTER);
        at(tag, 22, 20);
        Label name = display(new Label(titleText), "mode-card-title");
        at(name, 22, 64);
        Label text = new Label(descriptionText);
        text.getStyleClass().add("mode-card-description");
        at(text, 22, 108);
        card.getChildren().addAll(tag, name, text);
        return card;
    }

    private Pane addStart(Pane card, String label, GameMode mode) {
        Button start = new Button(label);
        start.getStyleClass().add("mode-start");
        start.setStyle(DISPLAY_FONT);
        start.setFocusTraversable(false);
        start.setMinSize(364, 48);
        start.setPrefSize(364, 48);
        start.setMaxSize(364, 48);
        start.setOnAction(event -> onStart.accept(mode, difficulty));
        at(start, 22, 336);
        card.getChildren().add(start);
        startButtons.add(start);
        card.setOnMouseEntered(event -> { selection.select(modes.indexOf(mode)); updateSelection(); });
        return card;
    }

    private Button footerButton(String text, double x, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add("mode-footer-button");
        button.setStyle(DISPLAY_FONT);
        button.setMinSize(180, 44);
        button.setPrefSize(180, 44);
        button.setMaxSize(180, 44);
        button.setOnAction(event -> action.run());
        at(button, x, 556);
        return button;
    }

    private static String difficultyNote(Difficulty value) {
        int total = Arrays.stream(TetrominoType.values()).mapToInt(value::weight).sum();
        String percent = String.format("%.2f%%", 100.0 * value.weight(TetrominoType.I) / total);
        int speed = value.speedStepMs() - 100;
        return "I " + percent + "  ·  " + (speed == 0 ? "기준 속도" : "속도 " + (speed > 0 ? "+" : "−") + Math.abs(speed) + "%");
    }

    private void updateSelection() {
        for (int index = 0; index < cards.size(); index++) {
            boolean selected = index == selection.selectedIndex();
            cards.get(index).pseudoClassStateChanged(SELECTED, selected);
            startButtons.get(index).pseudoClassStateChanged(SELECTED, selected);
        }
        for (Difficulty value : Difficulty.values()) {
            boolean chosen = value == difficulty;
            difficultyChips.get(value).pseudoClassStateChanged(SELECTED, chosen);
            difficultyChips.get(value).setText((chosen ? "● " : "") + value.toString().toUpperCase());
            difficultyNotes.get(value).pseudoClassStateChanged(SELECTED, chosen);
        }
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
