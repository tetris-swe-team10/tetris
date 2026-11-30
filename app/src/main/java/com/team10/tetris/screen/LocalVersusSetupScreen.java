package com.team10.tetris.screen;

import java.nio.file.Path;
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
import com.team10.tetris.ui.KeyText;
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

/**
 * 같은 PC 대전 설정 화면(모드·난이도·2인 키). V12 Wall Siege A3 시안(960x640)을 창 크기에 맞춰 확대·축소하고,
 * 창이 세로(너비 &lt; 높이)이면 Final v2 세로 시안(I-P8, 640x900)의 위아래로 쌓은 배치를 쓴다.
 */
public final class LocalVersusSetupScreen extends BorderPane {
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private final Consumer<VersusConfig> onStart;
    private final Map<VersusRule, Pane> modeCards = new EnumMap<>(VersusRule.class);
    private final Map<VersusRule, Label> modeChips = new EnumMap<>(VersusRule.class);
    private final Map<Difficulty, Button> difficultyChips = new EnumMap<>(Difficulty.class);
    private final Button start = new Button();
    private final DesignStage stage = new DesignStage();
    private final java.util.Map<Pane, Decor> decorOf = new java.util.IdentityHashMap<>();
    private final Map<VersusRule, Node[]> modeParts = new EnumMap<>(VersusRule.class);
    private Label title, eyebrow, intro, difficultyTitle, note;
    private Pane difficultyPanel;
    private Button configure, back;
    private boolean portrait, laidOut;
    private VersusRule rule = VersusRule.NORMAL;
    private Difficulty difficulty;
    private VersusKeyBindings keys;
    private final Path keyFile;
    private final Pane keySummary = new Pane();

    public LocalVersusSetupScreen(Consumer<VersusConfig> onStart, Runnable onBack, Difficulty initialDifficulty) {
        this(onStart, onBack, initialDifficulty, LocalVersusView.KEY_FILE);
    }

    public LocalVersusSetupScreen(Consumer<VersusConfig> onStart, Runnable onBack, Difficulty initialDifficulty, Path keyFile) {
        AppFonts.apply(this);
        this.onStart = Objects.requireNonNull(onStart);
        this.difficulty = Objects.requireNonNull(initialDifficulty);
        Objects.requireNonNull(onBack);
        this.keyFile = Objects.requireNonNull(keyFile);
        this.keys = VersusKeyBindings.load(this.keyFile);
        getStyleClass().add("versus-setup-screen");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/versus-setup.css")).toExternalForm());

        title = display(new Label("같은 PC 대전"), "setup-title");
        eyebrow = new Label("LOCAL VERSUS · 한 키보드로 두 사람");
        eyebrow.getStyleClass().add("setup-eyebrow");
        intro = new Label("모드를 고르고 난이도를 맞춘 뒤 대전을 시작합니다.");
        intro.getStyleClass().add("setup-note");

        List<Node> nodes = new ArrayList<>(List.of(title, eyebrow, intro));
        String[][] modes = {{"VERSUS", "일반", "2줄 이상을 자연 완성하면 그 줄 수만큼 상대에게 공격"},
                {"VERSUS", "아이템", "E·L·W로 지운 줄은 공격 없음 · B·K는 자신에게만 적용"},
                {"120초", "시간제한", "120초 후 점수 비교 · 같으면 무승부"}};
        for (VersusRule value : VersusRule.values()) {
            Pane card = modeCard(value, modes[value.ordinal()]);
            nodes.add(card);
        }

        difficultyPanel = panel(412, 92);
        difficultyTitle = new Label("난이도 (두 사람 동일)");
        difficultyTitle.getStyleClass().add("setup-panel-title");
        difficultyPanel.getChildren().add(difficultyTitle);
        for (Difficulty value : Difficulty.values()) {
            Button chip = new Button(value.toString().toUpperCase());
            chip.getStyleClass().add("setup-chip");
            chip.setFocusTraversable(false);
            size(chip, 104, 32);
            chip.setOnAction(event -> { difficulty = value; update(); requestFocus(); });
            difficultyChips.put(value, chip);
            difficultyPanel.getChildren().add(chip);
        }
        nodes.add(difficultyPanel);

        configure = button("2인 키 설정", "setup-secondary", 412, 44, 18);
        configure.setId("versus-configure-keys");
        configure.setOnAction(event -> VersusKeyDialog.show(getScene().getWindow(), keys, this.keyFile)
                .ifPresent(changed -> {
                    keys = changed;
                    drawKeySummary();
                }));
        start.getStyleClass().add("setup-start");
        start.setStyle(DISPLAY_FONT);
        start.setOnAction(event -> onStart.accept(VersusConfig.of(rule, difficulty)));
        note = new Label("대전 결과는 스코어보드에 저장하지 않습니다.");
        note.getStyleClass().add("setup-note");
        back = button("시작 화면으로", "setup-secondary", 180, 44, 18);
        back.setOnAction(event -> onBack.run());
        keySummary.setId("versus-key-summary");
        keySummary.getStyleClass().add("setup-panel");
        nodes.addAll(List.of(keySummary, configure, start, note, back));

        Region wall = new Region();
        wall.getStyleClass().add("setup-wall");
        Region dim = new Region();
        dim.getStyleClass().add("setup-dim");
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
        setOnKeyPressed(event -> {
            KeyCode key = event.getCode();
            if (key == KeyCode.LEFT || key == KeyCode.A) moveRule(-1);
            else if (key == KeyCode.RIGHT || key == KeyCode.D) moveRule(1);
            else if (key == KeyCode.UP || key == KeyCode.W) moveDifficulty(-1);
            else if (key == KeyCode.DOWN || key == KeyCode.S) moveDifficulty(1);
            else if (key == KeyCode.ENTER || key == KeyCode.SPACE) {
                if (getScene() != null && getScene().getFocusOwner() instanceof Button focused && focused != start) {
                    focused.fire();
                } else start.fire();
            }
            else if (key == KeyCode.ESCAPE) onBack.run();
            else return;
            update();
            event.consume();
        });
        update();
    }

    /** 세로 배치(I-P8)인지. 테스트용. */
    boolean portrait() { return portrait; }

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
        Label name = display(new Label(text[1]), "setup-mode-title");
        Label description = new Label(text[2]);
        description.getStyleClass().add("setup-mode-description");
        description.setWrapText(true);
        card.getChildren().addAll(chip, name, description);
        modeParts.put(value, new Node[] {chip, name, description});
        card.setOnMouseClicked(event -> { rule = value; update(); requestFocus(); });
        modeCards.put(value, card);
        modeChips.put(value, chip);
        return card;
    }

    /** 시안의 판 모양: 위쪽 하이라이트 선과 네 모서리 리벳이 있는 어두운 갈색 판. */
    private Pane panel(double width, double height) {
        Pane panel = new Pane();
        panel.getStyleClass().add("setup-panel");
        size(panel, width, height);
        decorOf.put(panel, decorate(panel, width, height));
        return panel;
    }

    /** 판의 하이라이트 선과 리벳. 판 크기·배치(가로/세로)가 바뀌면 {@link #fit}으로 다시 놓는다. */
    private final class Decor {
        final Region highlight = new Region();
        final List<Circle> rivets = new ArrayList<>();

        void fit(double width, double height) {
            size(highlight, width - 4, 1);
            double[][] corners = portrait
                    ? new double[][] {{10, 10}, {width - 10, 10}, {10, height - 10}, {width - 10, height - 10}}
                    : new double[][] {{8, 8}, {width - 12, 8}, {8, height - 16}, {width - 12, height - 16}};
            for (int i = 0; i < 4; i++) {
                rivets.get(i).setCenterX(corners[i][0]);
                rivets.get(i).setCenterY(corners[i][1]);
            }
        }
    }

    private Decor decorate(Pane panel, double width, double height) {
        Decor decor = new Decor();
        decor.highlight.getStyleClass().add("setup-highlight");
        panel.getChildren().add(decor.highlight);
        for (int i = 0; i < 4; i++) {
            Circle rivet = new Circle(2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            decor.rivets.add(rivet);
            panel.getChildren().add(rivet);
        }
        decor.fit(width, height);
        return decor;
    }

    // ---- 배치: 가로(V12 A3, 960x640)와 세로(I-P8, 640x900) ----

    private void applyLayout(boolean wantPortrait) {
        if (laidOut && portrait == wantPortrait) return;
        laidOut = true;
        portrait = wantPortrait;
        stage.setDesignSize(wantPortrait ? 640 : DesignStage.WIDTH, wantPortrait ? 900 : DesignStage.HEIGHT);
        if (wantPortrait) layoutPortrait(); else layoutLandscape();
        drawKeySummary();
        update();
    }

    private void layoutLandscape() {
        at(title, 56, 32);
        at(eyebrow, 58, 84);
        intro.setVisible(false);
        for (VersusRule value : VersusRule.values()) {
            Pane card = modeCards.get(value);
            size(card, 272, 170);
            at(card, 56 + 290 * value.ordinal(), 118);
            decorOf.get(card).fit(272, 170);
            Node[] part = modeParts.get(value);
            at(part[0], 16, 16);
            at(part[1], 16, 54);
            Label description = (Label) part[2];
            description.setPrefWidth(236);
            at(description, 16, 96);
        }
        size(difficultyPanel, 412, 92);
        at(difficultyPanel, 56, 304);
        decorOf.get(difficultyPanel).fit(412, 92);
        at(difficultyTitle, 16, 12);
        for (Difficulty value : Difficulty.values()) {
            Button chip = difficultyChips.get(value);
            size(chip, 104, 32);
            at(chip, 16 + 112 * value.ordinal(), 42);
        }
        size(configure, 412, 44);
        at(keySummary, 484, 304);
        at(configure, 56, 412);
        size(start, 412, 48);
        at(start, 56, 468);
        at(note, 56, 560);
        at(back, 724, 548);
    }

    private void layoutPortrait() {
        at(title, 24, 20);
        at(eyebrow, 26, 62);
        intro.setVisible(true);
        at(intro, 24, 88);
        for (VersusRule value : VersusRule.values()) {
            Pane card = modeCards.get(value);
            size(card, 592, 96);
            at(card, 24, 116 + 106 * value.ordinal());
            decorOf.get(card).fit(592, 96);
            Node[] part = modeParts.get(value);
            at(part[0], 18, 18);
            at(part[1], 18, 56);
            Label description = (Label) part[2];
            description.setPrefWidth(360);
            at(description, 208, 40);
        }
        size(difficultyPanel, 592, 92);
        at(difficultyPanel, 24, 436);
        decorOf.get(difficultyPanel).fit(592, 92);
        at(difficultyTitle, 18, 14);
        for (Difficulty value : Difficulty.values()) {
            Button chip = difficultyChips.get(value);
            size(chip, 180, 32);
            at(chip, 18 + 188 * value.ordinal(), 44);
        }
        size(configure, 288, 48);
        at(keySummary, 24, 540);
        at(configure, 24, 728);
        size(start, 288, 48);
        at(start, 328, 728);
        at(note, 24, 852);
        at(back, 436, 838);
    }

    private void drawKeySummary() {
        double width = portrait ? 592 : 420;
        size(keySummary, width, 172);
        keySummary.getChildren().clear();
        decorate(keySummary, width, 172);
        Label title = at(new Label("현재 2인 조작 키"), 16, 12);
        title.getStyleClass().add("setup-panel-title");
        keySummary.getChildren().add(title);

        GameCommand[] actions = {GameCommand.LEFT, GameCommand.RIGHT, GameCommand.ROTATE,
                GameCommand.DOWN, GameCommand.HARD_DROP, GameCommand.HOLD};
        String[] headings = {"왼쪽", "오른쪽", "회전", "내리기", "바로", "보관"};
        double column = (width - 110) / actions.length;
        for (int i = 0; i < actions.length; i++) {
            Label heading = keySummaryLabel(headings[i], "setup-key-caption", column - 5);
            keySummary.getChildren().add(at(heading, 94 + column * i, 41));
        }
        for (PlayerSide side : PlayerSide.values()) {
            double y = 65 + 42 * side.ordinal();
            Label player = display(new Label((side.ordinal() + 1) + "P"), "setup-player");
            keySummary.getChildren().add(at(player, 18, y + 2));
            for (int i = 0; i < actions.length; i++) {
                String value = KeyText.of(keys.keyFor(new VersusKeyBindings.Input(side, actions[i])));
                Label key = keySummaryLabel(value, "setup-key", column - 5);
                key.setId("versus-key-" + side.name() + "-" + actions[i].name());
                key.setTooltip(new javafx.scene.control.Tooltip(value));
                keySummary.getChildren().add(at(key, 94 + column * i, y));
            }
        }
    }

    private static Label keySummaryLabel(String text, String style, double width) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        size(label, width, 28);
        label.setAlignment(Pos.CENTER);
        return label;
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
