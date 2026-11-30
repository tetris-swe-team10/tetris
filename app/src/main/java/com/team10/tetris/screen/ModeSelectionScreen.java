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
import com.team10.tetris.ui.ItemPictogram;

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

/**
 * 게임 시작 전에 모드와 난이도를 고르는 화면. V12 Wall Siege A2 시안(960x640)을 창 크기에 맞춰 확대·축소하고,
 * 창이 세로(너비 &lt; 높이)이면 Final v2 세로 시안(I-P7, 640x900)의 위아래로 쌓은 배치를 쓴다.
 */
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

    // 가로·세로 배치를 바꿀 때 다시 놓는 조각들
    private final DesignStage stage = new DesignStage();
    private final List<CardParts> parts = new ArrayList<>();
    private final List<Node[]> itemSlots = new ArrayList<>();
    private final Label title, eyebrow, description, hint, itemNote;
    private final Button records, back;
    private ImageView preview;
    private boolean portrait, laidOut;

    /** 카드 하나의 안쪽 조각. 가로·세로 배치마다 크기와 위치가 다르다. */
    private record CardParts(Pane card, Region highlight, List<Circle> rivets, Label tag, Label title, Label text, Button start) { }

    public ModeSelectionScreen(BiConsumer<GameMode, Difficulty> onStart, Runnable onScoreboard, Runnable onBack,
            Difficulty initialDifficulty) {
        AppFonts.apply(this);
        this.onStart = Objects.requireNonNull(onStart);
        this.difficulty = Objects.requireNonNull(initialDifficulty);
        Objects.requireNonNull(onScoreboard);
        Objects.requireNonNull(onBack);
        getStyleClass().add("mode-selection-screen");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/mode-selection.css")).toExternalForm());

        title = display(new Label("모드 선택"), "mode-title");
        eyebrow = new Label("SELECT SESSION");
        eyebrow.getStyleClass().add("mode-eyebrow");
        description = new Label("게임 규칙과 난이도를 고른 뒤 바로 시작할 수 있습니다.");
        description.getStyleClass().add("mode-description");

        Pane normal = createNormalCard();
        Pane item = createItemCard();
        cards.add(normal);
        cards.add(item);
        itemNote = new Label("아이콘과 한글 이름으로 아이템 효과를 구분합니다.");
        itemNote.getStyleClass().add("mode-description");
        itemNote.setFont(javafx.scene.text.Font.font(itemNote.getFont().getFamily(), 12));
        item.getChildren().add(itemNote);

        records = footerButton("기록 보기", onScoreboard);
        back = footerButton("시작 화면으로", onBack);
        hint = new Label("← → 카드 이동  ·  ↑ ↓ 난이도  ·  Enter 시작  ·  Esc 뒤로");
        hint.getStyleClass().add("mode-hint");
        hint.setVisible(false); // 키 안내 줄은 시작 화면에만 둔다

        Region wall = new Region();
        wall.getStyleClass().add("mode-wall");
        Region dim = new Region();
        dim.getStyleClass().add("mode-dim");
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(title, eyebrow, description, normal, item, records, back, hint);
        setCenter(stage);
        applyLayout(false);
        // 창 모양이 바뀌면(가로↔세로) 배치도 바꾼다.
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) ->
                applyLayout(getWidth() > 0 && getWidth() < getHeight());
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);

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

    /** 세로 배치(I-P7)인지. 테스트용. */
    boolean portrait() { return portrait; }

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
        preview = new ImageView(new Image(Objects.requireNonNull(getClass().getResource(
                "/com/team10/tetris/wallsiege/preview-blocks.png")).toExternalForm()));
        preview.setFitWidth(72);
        preview.setFitHeight(48);
        card.getChildren().add(preview);
        for (Difficulty value : Difficulty.values()) {
            Button chip = new Button(value.toString().toUpperCase());
            chip.getStyleClass().add("mode-chip");
            chip.setFocusTraversable(false);
            chip.setMinSize(104, 32);
            chip.setPrefSize(104, 32);
            chip.setMaxSize(104, 32);
            chip.setOnAction(event -> { selectDifficulty(value); requestFocus(); });
            Label note = new Label(difficultyNote(value));
            note.getStyleClass().add("mode-chip-note");
            difficultyChips.put(value, chip);
            difficultyNotes.put(value, note);
            card.getChildren().addAll(chip, note);
        }
        return addStart(card, "일반 모드 시작", GameMode.NORMAL);
    }

    private Pane createItemCard() {
        Pane card = baseCard("ITEM MODE", 110, "아이템 모드", "10줄마다 NEXT에 아이템 신호 표시");
        String[][] items = {{"E", "작은 폭탄"}, {"B", "암전"}, {"K", "회전 잠금"}, {"L", "줄 삭제"}, {"W", "무게추"}};
        for (String[] entry : items) {
            ImageView pictogram = new ImageView(ItemPictogram.image(entry[0]));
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
            slot.setAccessibleText(entry[0] + " " + entry[1]);
            slot.getStyleClass().add("mode-item-slot");
            slot.setMinSize(64, 84);
            slot.setPrefSize(64, 84);
            slot.setMaxSize(64, 84);
            slot.setAlignment(Pos.CENTER);
            Label name = new Label(entry[1]);
            name.getStyleClass().add("mode-item-name");
            name.setPrefWidth(72);
            name.setAlignment(Pos.TOP_CENTER);
            itemSlots.add(new Node[] {slot, name});
            card.getChildren().addAll(slot, name);
        }
        return addStart(card, "아이템 모드 시작", GameMode.ITEM);
    }

    private Pane baseCard(String chipText, double chipWidth, String titleText, String descriptionText) {
        Pane card = new Pane();
        card.getStyleClass().add("mode-card");
        Region highlight = new Region();
        highlight.getStyleClass().add("mode-card-highlight");
        card.getChildren().add(highlight);
        List<Circle> rivets = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Circle rivet = new Circle(2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            rivets.add(rivet);
            card.getChildren().add(rivet);
        }
        Label tag = new Label(chipText);
        tag.getStyleClass().add("mode-tag");
        tag.setMinSize(chipWidth, 32);
        tag.setPrefSize(chipWidth, 32);
        tag.setMaxSize(chipWidth, 32);
        tag.setAlignment(Pos.CENTER);
        Label name = display(new Label(titleText), "mode-card-title");
        Label text = new Label(descriptionText);
        text.getStyleClass().add("mode-card-description");
        card.getChildren().addAll(tag, name, text);
        parts.add(new CardParts(card, highlight, rivets, tag, name, text, null));
        return card;
    }

    private Pane addStart(Pane card, String label, GameMode mode) {
        Button start = new Button(label);
        start.getStyleClass().add("mode-start");
        start.setStyle(DISPLAY_FONT);
        start.setFocusTraversable(false);
        start.setOnAction(event -> onStart.accept(mode, difficulty));
        card.getChildren().add(start);
        startButtons.add(start);
        int last = parts.size() - 1;
        CardParts old = parts.get(last);
        parts.set(last, new CardParts(old.card(), old.highlight(), old.rivets(), old.tag(), old.title(), old.text(), start));
        card.setOnMouseEntered(event -> { selection.select(modes.indexOf(mode)); updateSelection(); });
        return card;
    }

    private Button footerButton(String text, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add("mode-footer-button");
        button.setStyle(DISPLAY_FONT);
        button.setOnAction(event -> action.run());
        return button;
    }

    // ---- 배치: 가로(V12 A2, 960x640)와 세로(I-P7, 640x900) ----

    private void applyLayout(boolean wantPortrait) {
        if (laidOut && portrait == wantPortrait) return;
        laidOut = true;
        portrait = wantPortrait;
        stage.setDesignSize(wantPortrait ? 640 : DesignStage.WIDTH, wantPortrait ? 900 : DesignStage.HEIGHT);
        if (wantPortrait) layoutPortrait(); else layoutLandscape();
        updateSelection();
    }

    private void layoutLandscape() {
        at(title, 56, 36);
        at(eyebrow, 58, 88);
        description.setPrefWidth(404);
        description.setAlignment(Pos.TOP_RIGHT);
        at(description, 500, 56);
        card(parts.get(0), 56, 124, 412, 408, 8, 0);
        card(parts.get(1), 492, 124, 412, 408, 8, 0);
        CardParts normal = parts.get(0);
        place(normal, 22, 20, 22, 64, 22, 108, 22, 336, 364);
        at(preview, 310, 22);
        for (Difficulty value : Difficulty.values()) {
            double y = 148 + 50 * value.ordinal();
            at(difficultyChips.get(value), 22, y);
            at(difficultyNotes.get(value), 140, y + 6);
        }
        place(parts.get(1), 22, 20, 22, 64, 22, 108, 22, 336, 364);
        for (int i = 0; i < itemSlots.size(); i++) {
            double x = 22 + 74 * i;
            at(itemSlots.get(i)[0], x, 146);
            at(itemSlots.get(i)[1], x - 4, 236);
        }
        itemNote.setVisible(false);
        footer(records, 56, 556, 180, 44);
        footer(back, 252, 556, 180, 44);
        hint.setPrefWidth(404);
        hint.setAlignment(Pos.TOP_RIGHT);
        at(hint, 500, 568);
    }

    private void layoutPortrait() {
        at(title, 24, 20);
        at(eyebrow, 26, 62);
        description.setPrefWidth(592);
        description.setAlignment(Pos.TOP_LEFT);
        at(description, 24, 88);
        card(parts.get(0), 24, 116, 592, 300, 10, 2);
        card(parts.get(1), 24, 432, 592, 356, 10, 2);
        place(parts.get(0), 24, 22, 24, 66, 24, 110, 24, 228, 544);
        at(preview, 496, 24);
        double[] chipX = {24, 208, 392};
        for (Difficulty value : Difficulty.values()) {
            double x = chipX[value.ordinal()];
            at(difficultyChips.get(value), x, 146);
            at(difficultyNotes.get(value), x, 186);
        }
        place(parts.get(1), 24, 22, 24, 66, 24, 110, 24, 284, 544);
        for (int i = 0; i < itemSlots.size(); i++) {
            double x = 24 + 120 * i;
            at(itemSlots.get(i)[0], x, 144);
            at(itemSlots.get(i)[1], x - 4, 234);
        }
        itemNote.setVisible(true);
        itemNote.setPrefWidth(544);
        at(itemNote, 24, 258);
        footer(records, 24, 840, 288, 44);
        footer(back, 328, 840, 288, 44);
        hint.setPrefWidth(592);
        hint.setAlignment(Pos.TOP_LEFT);
        at(hint, 24, 804);
    }

    private static void card(CardParts p, double x, double y, double width, double height, double near, double highlightAt) {
        p.card().setMinSize(width, height);
        p.card().setPrefSize(width, height);
        p.card().setMaxSize(width, height);
        at(p.card(), x, y);
        p.highlight().setMinSize(width - 4, 1);
        p.highlight().setPrefSize(width - 4, 1);
        p.highlight().setMaxSize(width - 4, 1);
        at(p.highlight(), highlightAt, highlightAt);
        double far = near + 4;
        double[][] corners = {{near, near}, {width - far, near}, {near, height - far}, {width - far, height - far}};
        for (int i = 0; i < 4; i++) {
            p.rivets().get(i).setCenterX(corners[i][0]);
            p.rivets().get(i).setCenterY(corners[i][1]);
        }
    }

    private static void place(CardParts p, double tagX, double tagY, double titleX, double titleY, double textX, double textY,
            double startX, double startY, double startWidth) {
        at(p.tag(), tagX, tagY);
        at(p.title(), titleX, titleY);
        at(p.text(), textX, textY);
        p.start().setMinSize(startWidth, 48);
        p.start().setPrefSize(startWidth, 48);
        p.start().setMaxSize(startWidth, 48);
        at(p.start(), startX, startY);
    }

    private static void footer(Button button, double x, double y, double width, double height) {
        button.setMinSize(width, height);
        button.setPrefSize(width, height);
        button.setMaxSize(width, height);
        at(button, x, y);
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
