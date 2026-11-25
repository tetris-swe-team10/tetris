package com.team10.tetris.screen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import com.team10.tetris.game.Difficulty;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.versus.PlayerSide;
import com.team10.tetris.game.versus.VersusConfig;
import com.team10.tetris.game.versus.VersusRule;
import com.team10.tetris.input.VersusKeyBindings;
import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.DesignStage;
import com.team10.tetris.ui.LocalVersusView;
import com.team10.tetris.ui.VersusKeyDialog;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/** 같은 PC 대전 설정 화면(모드·난이도·2인 키). V12 Wall Siege A3 시안(960x640)을 창 크기에 맞춰 확대·축소한다. */
public final class LocalVersusSetupScreen extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final GameCommand[] KEY_ORDER = {GameCommand.LEFT, GameCommand.RIGHT, GameCommand.ROTATE,
            GameCommand.DOWN, GameCommand.HARD_DROP, GameCommand.HOLD};
    private final Consumer<VersusConfig> onStart;
    private final Map<VersusRule, Pane> modeCards = new EnumMap<>(VersusRule.class);
    private final Map<VersusRule, Label> modeChips = new EnumMap<>(VersusRule.class);
    private final Map<Difficulty, Button> difficultyChips = new EnumMap<>(Difficulty.class);
    private final Pane keyPanel = new Pane();
    private final Button start = new Button();
    private VersusRule rule = VersusRule.NORMAL;
    private Difficulty difficulty;
    private VersusKeyBindings keys;

    public LocalVersusSetupScreen(Consumer<VersusConfig> onStart, Runnable onBack, Difficulty initialDifficulty) {
        AppFonts.apply(this);
        this.onStart = Objects.requireNonNull(onStart);
        this.difficulty = Objects.requireNonNull(initialDifficulty);
        Objects.requireNonNull(onBack);
        this.keys = VersusKeyBindings.load(LocalVersusView.KEY_FILE);
        getStyleClass().add("versus-setup-screen");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/versus-setup.css")).toExternalForm());

        Label title = at(display(new Label("같은 PC 대전"), "setup-title"), 56, 32);
        Label eyebrow = at(new Label("LOCAL VERSUS · 한 키보드로 두 사람"), 58, 84);
        eyebrow.getStyleClass().add("setup-eyebrow");

        List<Node> nodes = new ArrayList<>(List.of(title, eyebrow));
        String[][] modes = {{"VERSUS", "일반", "2줄 이상을 자연 완성하면 그 줄 수만큼 상대에게 공격"},
                {"VERSUS", "아이템", "E·L·W로 지운 줄은 공격 없음 · B·K는 자신에게만 적용"},
                {"120초", "시간제한", "120초 후 점수 비교 · 같으면 무승부"}};
        for (VersusRule value : VersusRule.values()) {
            Pane card = modeCard(value, modes[value.ordinal()]);
            at(card, 56 + 290 * value.ordinal(), 118);
            nodes.add(card);
        }

        Pane difficultyPanel = panel(412, 92);
        at(difficultyPanel, 56, 304);
        Label difficultyTitle = at(new Label("난이도 (두 사람 동일)"), 16, 12);
        difficultyTitle.getStyleClass().add("setup-panel-title");
        difficultyPanel.getChildren().add(difficultyTitle);
        for (Difficulty value : Difficulty.values()) {
            Button chip = new Button(value.toString().toUpperCase());
            chip.getStyleClass().add("setup-chip");
            chip.setFocusTraversable(false);
            size(chip, 104, 32);
            chip.setOnAction(event -> { difficulty = value; update(); requestFocus(); });
            at(chip, 16 + 112 * value.ordinal(), 42);
            difficultyChips.put(value, chip);
            difficultyPanel.getChildren().add(chip);
        }
        nodes.add(difficultyPanel);

        at(keyPanel, 484, 304);
        keyPanel.getStyleClass().add("setup-panel");
        size(keyPanel, 420, 212);
        nodes.add(keyPanel);

        Button configure = button("2인 키 설정", "setup-secondary", 412, 44, 18);
        configure.setOnAction(event -> VersusKeyDialog.show(getScene().getWindow(), keys, LocalVersusView.KEY_FILE)
                .ifPresent(changed -> { keys = changed; drawKeys(); }));
        at(configure, 56, 412);
        start.getStyleClass().add("setup-start");
        start.setStyle(DISPLAY_FONT);
        size(start, 412, 48);
        start.setOnAction(event -> onStart.accept(VersusConfig.of(rule, difficulty)));
        at(start, 56, 468);
        Label note = at(new Label("대전 결과는 스코어보드에 저장하지 않습니다."), 56, 560);
        note.getStyleClass().add("setup-note");
        Button back = button("시작 화면으로", "setup-secondary", 180, 44, 18);
        back.setOnAction(event -> onBack.run());
        at(back, 724, 548);
        nodes.addAll(List.of(configure, start, note, back));

        Region wall = new Region();
        wall.getStyleClass().add("setup-wall");
        Region dim = new Region();
        dim.getStyleClass().add("setup-dim");
        DesignStage stage = new DesignStage();
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(nodes.toArray(new Node[0]));
        setCenter(stage);

        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            KeyCode key = event.getCode();
            if (key == KeyCode.LEFT || key == KeyCode.A) moveRule(-1);
            else if (key == KeyCode.RIGHT || key == KeyCode.D) moveRule(1);
            else if (key == KeyCode.UP || key == KeyCode.W) moveDifficulty(-1);
            else if (key == KeyCode.DOWN || key == KeyCode.S) moveDifficulty(1);
            else if (key == KeyCode.ENTER || key == KeyCode.SPACE) start.fire();
            else if (key == KeyCode.ESCAPE) onBack.run();
            else return;
            update();
            event.consume();
        });
        drawKeys();
        update();
    }

    public void requestMenuFocus() { requestFocus(); }

    public VersusRule selectedRule() { return rule; }

    public Difficulty selectedDifficulty() { return difficulty; }

    private void moveRule(int step) {
        VersusRule[] all = VersusRule.values();
        rule = all[Math.floorMod(rule.ordinal() + step, all.length)];
    }

    private void moveDifficulty(int step) {
        Difficulty[] all = Difficulty.values();
        difficulty = all[Math.floorMod(difficulty.ordinal() + step, all.length)];
    }

    private Pane modeCard(VersusRule value, String[] text) {
        Pane card = panel(272, 170);
        card.getStyleClass().add("setup-mode");
        if (value == VersusRule.NORMAL) card.getStyleClass().add("setup-mode-versus");
        Label chip = new Label(text[0]);
        chip.getStyleClass().add("setup-tag");
        size(chip, 80, 26);
        chip.setAlignment(Pos.CENTER);
        at(chip, 16, 16);
        Label name = display(new Label(text[1]), "setup-mode-title");
        at(name, 16, 54);
        Label description = new Label(text[2]);
        description.getStyleClass().add("setup-mode-description");
        description.setWrapText(true);
        description.setPrefWidth(236);
        at(description, 16, 96);
        card.getChildren().addAll(chip, name, description);
        card.setOnMouseClicked(event -> { rule = value; update(); requestFocus(); });
        modeCards.put(value, card);
        modeChips.put(value, chip);
        return card;
    }

    /** 시안의 판 모양: 위쪽 하이라이트 선과 네 모서리 리벳이 있는 어두운 갈색 판. */
    private static Pane panel(double width, double height) {
        Pane panel = new Pane();
        panel.getStyleClass().add("setup-panel");
        size(panel, width, height);
        decorate(panel, width, height);
        return panel;
    }

    private static void decorate(Pane panel, double width, double height) {
        Region highlight = new Region();
        highlight.getStyleClass().add("setup-highlight");
        size(highlight, width - 4, 1);
        panel.getChildren().add(highlight);
        for (double[] corner : new double[][] {{8, 8}, {width - 12, 8}, {8, height - 16}, {width - 12, height - 16}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            panel.getChildren().add(rivet);
        }
    }

    private void drawKeys() {
        keyPanel.getChildren().clear();
        decorate(keyPanel, 420, 212);
        Label title = at(new Label("2인 키"), 16, 12);
        title.getStyleClass().add("setup-panel-title");
        keyPanel.getChildren().add(title);
        for (PlayerSide side : PlayerSide.values()) {
            double y = 40 + 72 * side.ordinal();
            Label name = at(display(new Label("PLAYER " + (side.ordinal() + 1)), "setup-player"), 16, y + 2);
            keyPanel.getChildren().add(name);
            double x = 100;
            for (GameCommand command : KEY_ORDER) {
                String text = keyText(keys.keyFor(new VersusKeyBindings.Input(side, command)));
                double width = text.length() > 1 && !isArrow(text) ? 56 : 30;
                Label cap = new Label(text);
                cap.getStyleClass().add("setup-key");
                size(cap, width, 28);
                cap.setAlignment(Pos.CENTER);
                at(cap, x, y);
                Label caption = new Label(caption(command));
                caption.getStyleClass().add("setup-key-caption");
                at(caption, x, y + 32);
                keyPanel.getChildren().addAll(cap, caption);
                x += width + 18;
            }
        }
        Label hint = at(new Label("ESC 양쪽 일시정지 · 1인 키 설정과 별도로 저장"), 16, 174);
        hint.getStyleClass().add("setup-key-hint");
        keyPanel.getChildren().add(hint);
    }

    private static String caption(GameCommand command) {
        return switch (command) {
            case LEFT -> "←";
            case RIGHT -> "→";
            case ROTATE -> "회전";
            case DOWN -> "내리기";
            case HARD_DROP -> "바로";
            case HOLD -> "보관";
        };
    }

    private static boolean isArrow(String text) {
        return "←→↑↓".contains(text);
    }

    static String keyText(KeyCode code) {
        return switch (code) {
            case LEFT -> "←";
            case RIGHT -> "→";
            case UP -> "↑";
            case DOWN -> "↓";
            case SPACE -> "Space";
            case ENTER -> "Enter";
            case SLASH -> "/";
            case PERIOD -> ".";
            case COMMA -> ",";
            case SEMICOLON -> ";";
            case QUOTE -> "'";
            case OPEN_BRACKET -> "[";
            case CLOSE_BRACKET -> "]";
            case BACK_SLASH -> "\\";
            case MINUS -> "-";
            case EQUALS -> "=";
            case BACK_QUOTE -> "`";
            default -> code.getName();
        };
    }

    private void update() {
        for (VersusRule value : VersusRule.values()) {
            boolean chosen = value == rule;
            modeCards.get(value).pseudoClassStateChanged(SELECTED, chosen);
            Label chip = modeChips.get(value);
            chip.pseudoClassStateChanged(SELECTED, chosen);
            String base = value == VersusRule.TIME_LIMIT ? "120초" : "VERSUS";
            chip.setText((chosen ? "● " : "") + base);
        }
        for (Difficulty value : Difficulty.values()) {
            boolean chosen = value == difficulty;
            difficultyChips.get(value).pseudoClassStateChanged(SELECTED, chosen);
            difficultyChips.get(value).setText((chosen ? "● " : "") + value.toString().toUpperCase());
        }
        start.setText("▶ 대전 시작");
    }

    private static Button button(String text, String styleClass, double width, double height, double fontSize) {
        Button button = new Button(text);
        button.getStyleClass().add(styleClass);
        button.setStyle(DISPLAY_FONT);
        size(button, width, height);
        return button;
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
