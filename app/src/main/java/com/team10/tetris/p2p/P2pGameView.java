package com.team10.tetris.p2p;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.game.versus.AttackLines;
import com.team10.tetris.game.versus.VersusResult;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.net.P2pRole;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.P2pSettingsPane;
import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.BoardRenderer;
import com.team10.tetris.ui.DesignStage;
import com.team10.tetris.ui.KeyText;

import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * P2P 대전 화면: 왼쪽 큰 내 보드, 오른쪽 작은 상대 보드(받은 최신 상태). 조작 키는 1인 게임 설정과 같다.
 * V12 Wall Siege E1~E4(대전 · 랙 경고 · 연결 끊김 · 결과) 시안(960x640)을 창 크기에 맞춰 확대·축소한다. 스크롤을 쓰지 않는다.
 * 결과가 나오면 결과와 [대기실로] 버튼을 보여 준다(D-012). 연결이 끊겼으면 [처음 화면으로]만 보여 준다.
 */
public final class P2pGameView extends BorderPane {

    private static final int FIRST_REPEAT_MS = 200;
    private static final int REPEAT_MS = 100;
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";

    private final P2pMatch match;
    private final BoardRenderer renderer;
    private final GameSettings settings;
    private final Consumer<DisplayMode> onDisplayModeChanged;
    /** 조작 키. ESC 설정 창에서 바꾸면 창을 닫을 때 다시 읽는다. */
    private GameKeyBindings keys;
    private final Runnable onBackToLobby;
    private final Runnable onLeaveAfterDisconnect;
    private final Canvas[] boards = {new Canvas(240, 480), new Canvas(160, 320)};
    private final Canvas next = new Canvas(84, 84);
    /** 다음에 받을 공격 줄(회색 칸)을 그림으로 보여 준다. */
    private final Canvas pendingAttack = new Canvas(84, 168);
    private final Region[] gaugeFill = {new Region(), new Region()};
    private double[] gaugeInner = {497, 337};
    private double[] gaugeX = {388, 824}, gaugeY = {80, 80}, gaugeWidth = {16, 12};
    private final DesignStage stage = new DesignStage();
    private boolean portrait, orientationApplied;
    /** 가로 배치의 (위치) 기록. 세로 배치를 걷어낼 때 돌려놓는다. */
    private final Map<Node, double[]> landscapeSpots = new java.util.LinkedHashMap<>();
    private Label myName, peerName, note;
    private Region myFrame, peerFrame, myGauge, peerGauge;
    private Pane nextPanel, pendingPanel, centerPanel;
    private Pane overlayPanel;
    private boolean overlayIsDisconnect;
    // 세로 시안(I-P4)에서만 보이는 글자: SCORE·LINES 따로, 방식·난이도 줄, 받은 공격 줄 수, 시간제한 남은 시간
    private final Label portraitScoreCap = new Label("SCORE"), portraitScore = new Label();
    private final Label portraitLinesCap = new Label("LINES"), portraitLines = new Label();
    private final Label portraitMode = new Label(), portraitPending = new Label();
    private final Label portraitClockCap = new Label(), portraitClock = new Label();
    private final Label[] scores = {new Label(), new Label()};
    private final Label waitingOpponent = new Label();
    private final Label clockCaption = new Label(), clock = new Label();
    private final Label latencyChip = new Label();
    private final Label lagWarning = new Label("연결이 느립니다.\n네트워크 상태를 확인하세요.");
    private final Region lagBox = new Region();
    private final Region overlayDim = new Region();
    private final Pane overlay = new Pane();
    private final Pane menuLayer = new Pane();
    private final Label controls = new Label();
    /** ESC 설정 창. 닫혀 있으면 null. 열려 있어도 게임은 계속 진행한다. */
    private P2pSettingsPane menu;
    private final List<Button> overlayButtons = new ArrayList<>();
    private final Set<KeyCode> held = new HashSet<>();
    private final Map<KeyCode, Integer> repeatAfterMs = new HashMap<>();
    private final AnimationTimer timer;
    private boolean overlayShown;

    /**
     * @param settings              조작 키·색맹 모드를 읽고, ESC 설정 창에서 바꾼다
     * @param onDisplayModeChanged  설정 창에서 화면 모드를 바꿨을 때 창에 적용하는 방법
     * @param onBackToLobby         결과 화면에서 [대기실로], 또는 기권했을 때
     * @param onLeaveAfterDisconnect 연결이 끊겼거나 결과 화면에서 [처음 화면으로]
     */
    public P2pGameView(P2pMatch match, BoardRenderer renderer, GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged, Runnable onBackToLobby, Runnable onLeaveAfterDisconnect) {
        this.match = Objects.requireNonNull(match);
        this.renderer = Objects.requireNonNull(renderer);
        this.settings = Objects.requireNonNull(settings);
        match.configureDemo(settings.isDemoMode());
        this.onDisplayModeChanged = Objects.requireNonNull(onDisplayModeChanged);
        this.keys = settings.getKeyBindings();
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        this.onBackToLobby = Objects.requireNonNull(onBackToLobby);
        this.onLeaveAfterDisconnect = Objects.requireNonNull(onLeaveAfterDisconnect);
        AppFonts.apply(this);
        getStyleClass().add("p2p-game");
        getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/p2p-game.css")).toExternalForm());

        String me = match.role() == P2pRole.SERVER ? "나 (서버)" : "나 (클라이언트)";
        String peer = match.role() == P2pRole.SERVER ? "상대 (클라이언트)" : "상대 (서버)";
        List<Node> nodes = new ArrayList<>();
        myName = at(display(new Label(me), "p2p-name"), 120, 24);
        peerName = at(display(new Label(peer), "p2p-name"), 640, 24);
        peerName.getStyleClass().add("p2p-name-peer");
        scores[0].getStyleClass().add("p2p-score");
        scores[1].getStyleClass().add("p2p-score");
        at(scores[0], 120, 52);
        at(scores[1], 640, 48);
        myFrame = frame(120, 80, 260, 500);
        at(boards[0], 130, 90);
        peerFrame = frame(640, 80, 180, 340);
        at(boards[1], 650, 90);
        waitingOpponent.getStyleClass().add("p2p-waiting");
        waitingOpponent.setPrefWidth(160);
        waitingOpponent.setAlignment(Pos.CENTER);
        waitingOpponent.setWrapText(true);
        at(waitingOpponent, 650, 120);
        nextPanel = sidePanel("NEXT", next, 10, 80);
        pendingPanel = sidePanel("다음 공격", pendingAttack, 10, 240, 210);
        myGauge = gauge(388, 80, 16, 500);
        peerGauge = gauge(824, 80, 12, 340);
        for (int i = 0; i < 2; i++) {
            Region fill = gaugeFill[i];
            fill.getStyleClass().add("p2p-gauge-fill");
            fill.setMouseTransparent(true);
        }
        centerPanel = centerPanel();
        latencyChip.getStyleClass().add("p2p-latency");
        size(latencyChip, 100, 30);
        latencyChip.setAlignment(Pos.CENTER);
        at(latencyChip, 420, 296);
        lagBox.getStyleClass().add("p2p-lag-box");
        size(lagBox, 200, 96);
        at(lagBox, 420, 340);
        lagWarning.getStyleClass().add("p2p-lag-text");
        at(lagWarning, 432, 352);
        controls.setText(controlsText());
        controls.getStyleClass().add("p2p-controls");
        at(controls, 640, 448);
        note = new Label("내 화면은 내 엔진, 상대 화면은 받은 스냅샷을 그립니다.");
        note.getStyleClass().add("p2p-note");
        at(note, 640, 500);
        nodes.addAll(List.of(myName, peerName, scores[0], scores[1], myFrame, boards[0], peerFrame, boards[1], waitingOpponent,
                nextPanel, pendingPanel, myGauge, gaugeFill[0], peerGauge, gaugeFill[1], centerPanel, latencyChip, lagBox,
                lagWarning, controls, note));
        for (Label label : new Label[] {portraitScoreCap, portraitLinesCap, portraitClockCap}) label.getStyleClass().add("p2p-portrait-cap");
        portraitScore.getStyleClass().add("p2p-portrait-score");
        portraitLines.getStyleClass().add("p2p-portrait-lines");
        portraitMode.getStyleClass().add("p2p-portrait-dim");
        portraitPending.getStyleClass().add("p2p-portrait-pending");
        portraitClock.getStyleClass().add("p2p-portrait-clock");
        for (Label label : new Label[] {portraitScore, portraitLines, portraitClock}) {
            label.setStyle("-fx-font-family: '" + AppFonts.NUMERIC_FAMILY + "';");
        }
        for (Label label : new Label[] {portraitScoreCap, portraitScore, portraitLinesCap, portraitLines, portraitMode,
                portraitPending, portraitClockCap, portraitClock}) {
            label.setVisible(false);
            label.setMouseTransparent(true);
            nodes.add(label);
        }

        Region sky = new Region();
        sky.getStyleClass().add("p2p-sky");
        sky.setEffect(new GaussianBlur(4));
        sky.setCache(true);
        Region wall = new Region();
        wall.getStyleClass().add("p2p-wall");
        wall.setEffect(new GaussianBlur(4));
        wall.setCache(true);
        Region dim = new Region();
        dim.getStyleClass().add("p2p-dim");
        overlayDim.getStyleClass().add("p2p-overlay-dim");
        overlayDim.setVisible(false);
        overlay.setPickOnBounds(false);
        overlay.setPrefSize(960, 640);
        menuLayer.setPickOnBounds(false);
        menuLayer.setPrefSize(960, 640);
        stage.fullBleed(sky);
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(nodes.toArray(new Node[0]));
        stage.fullBleed(overlayDim);
        stage.layer(overlay);
        stage.layer(menuLayer);
        setCenter(stage);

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
        applyOrientation();
        // 창이 세로(너비 < 높이)면 Final v2 세로 시안(I-P4·19, 640×900) 배치로 바꾼다.
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) -> applyOrientation();
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);
        redraw();
    }

    // ---- 가로(960×640)와 세로(640×900) 배치 ----

    private void applyOrientation() {
        boolean wantPortrait = getWidth() > 0 && getWidth() < getHeight();
        if (orientationApplied && wantPortrait == portrait) return;
        if (landscapeSpots.isEmpty()) {
            for (Node node : List.of(myName, peerName, scores[0], scores[1], myFrame, boards[0], peerFrame, boards[1],
                    waitingOpponent, nextPanel, pendingPanel, latencyChip, lagBox, lagWarning, controls, note)) {
                landscapeSpots.put(node, new double[] {node.getLayoutX(), node.getLayoutY()});
            }
        }
        orientationApplied = true;
        portrait = wantPortrait;
        double width = portrait ? 640 : 960, height = portrait ? 900 : 640;
        stage.setDesignSize(width, height);
        overlay.setPrefSize(width, height);
        menuLayer.setPrefSize(width, height);
        if (menu != null) menu.setPrefSize(width, height);
        // 먼저 가로 배치로 돌려 놓고, 세로이면 시안 자리로 옮긴다.
        landscapeSpots.forEach((node, spot) -> {
            node.setScaleX(1);
            node.setScaleY(1);
            node.relocate(spot[0], spot[1]);
        });
        controls.setStyle("");
        waitingOpponent.setPrefWidth(160);
        size(myGauge, 16, 500);
        at(myGauge, 388, 80);
        size(peerGauge, 12, 340);
        at(peerGauge, 824, 80);
        gaugeInner = new double[] {497, 337};
        gaugeX = new double[] {388, 824};
        gaugeY = new double[] {80, 80};
        gaugeWidth = new double[] {16, 12};
        note.setText("내 화면은 내 엔진, 상대 화면은 받은 스냅샷을 그립니다.");
        for (Node plain : List.of(nextPanel)) plain.getStyleClass().remove("p2p-portrait-plain");
        centerPanel.setVisible(true);
        scores[0].setVisible(true);
        for (Label label : new Label[] {portraitScoreCap, portraitScore, portraitLinesCap, portraitLines, portraitMode,
                portraitPending, portraitClockCap, portraitClock}) label.setVisible(false);
        if (portrait) layoutPortrait();
        positionOverlay();
        redraw();
    }

    /** 위쪽 왼쪽 모서리가 (x, y)에 오도록 배율을 주고 옮긴다(배율은 가운데 기준이라 보정). */
    private static void spot(Node node, double x, double y, double scaleX, double scaleY, double width, double height) {
        node.setScaleX(scaleX);
        node.setScaleY(scaleY);
        node.relocate(x - width * (1 - scaleX) / 2, y - height * (1 - scaleY) / 2);
    }

    private void layoutPortrait() {
        at(myName, 20, 24);
        at(peerName, 356, 444);
        scores[0].setVisible(false);
        at(scores[1], 356, 462);
        spot(myFrame, 20, 150, 300 / 260.0, 580 / 500.0, 260, 500);
        spot(boards[0], 28.4, 156.8, 1.18, 1.18, 240, 480);
        spot(peerFrame, 356, 490, 150 / 180.0, 300 / 340.0, 180, 340);
        spot(boards[1], 359, 496, 0.9, 0.9, 160, 320);
        at(waitingOpponent, 356, 600);
        waitingOpponent.setPrefWidth(150);
        at(nextPanel, 348, 138);
        nextPanel.getStyleClass().add("p2p-portrait-plain");
        spot(pendingPanel, 524, 232, 0.8, 0.8, 100, 210);
        size(myGauge, 14, 330);
        at(myGauge, 326, 400);
        size(peerGauge, 10, 300);
        at(peerGauge, 512, 490);
        gaugeInner = new double[] {327, 297};
        gaugeX = new double[] {326, 512};
        gaugeY = new double[] {400, 490};
        gaugeWidth = new double[] {14, 10};
        centerPanel.setVisible(false);
        at(latencyChip, 356, 296);
        at(lagBox, 356, 336);
        at(lagWarning, 368, 348);
        at(controls, 20, 750);
        at(note, 356, 808);
        note.setText("상대 화면 · 받은 스냅샷");
        at(portraitScoreCap, 20, 46);
        at(portraitScore, 20, 60);
        at(portraitLinesCap, 250, 46);
        at(portraitLines, 250, 60);
        at(portraitMode, 360, 72);
        at(portraitPending, 250, 118);
        at(portraitClockCap, 470, 150);
        at(portraitClock, 470, 172);
        for (Label label : new Label[] {portraitScoreCap, portraitScore, portraitLinesCap, portraitLines, portraitMode,
                portraitPending}) label.setVisible(true);
        portraitMode.setText(match.config().rule().label() + " · " + match.config().difficulty().toString().toUpperCase());
    }

    /** 결과·끊김 창을 지금 배치의 가운데(세로는 위에서 220/300)에 놓는다. */
    private void positionOverlay() {
        if (overlayPanel == null) return;
        double width = overlayPanel.getPrefWidth();
        at(overlayPanel, ((portrait ? 640 : 960) - width) / 2,
                overlayIsDisconnect ? (portrait ? 300 : 170) : (portrait ? 220 : 100));
    }

    // ---- 화면 조각 ----

    private Pane centerPanel() {
        Pane panel = panel(200, 200);
        Label chip = new Label("● " + match.config().rule().label());
        chip.getStyleClass().add("p2p-chip");
        size(chip, 120, 26);
        chip.setAlignment(Pos.CENTER);
        at(chip, 40, 14);
        clockCaption.getStyleClass().add("p2p-caption");
        center(clockCaption, 58);
        clock.getStyleClass().add("p2p-clock");
        clock.setStyle(DISPLAY_FONT);
        center(clock, 78);
        Label level = new Label(match.config().difficulty().toString().toUpperCase() + " · 두 사람 동일");
        level.getStyleClass().add("p2p-level");
        center(level, 146);
        panel.getChildren().addAll(chip, clockCaption, clock, level);
        return at(panel, 420, 80);
    }

    private Pane sidePanel(String title, Canvas canvas, double x, double y) { return sidePanel(title, canvas, x, y, 150); }

    private Pane sidePanel(String title, Canvas canvas, double x, double y, double height) {
        Pane panel = panel(100, height);
        Label caption = at(new Label(title), 12, 10);
        caption.getStyleClass().add("p2p-caption-small");
        at(canvas, 8, 32);
        panel.getChildren().addAll(caption, canvas);
        return at(panel, x, y);
    }

    private static Region frame(double x, double y, double width, double height) {
        Region frame = at(new Region(), x, y);
        frame.getStyleClass().add("p2p-board-frame");
        size(frame, width, height);
        frame.setMouseTransparent(true);
        return frame;
    }

    private static Region gauge(double x, double y, double width, double height) {
        Region gauge = at(new Region(), x, y);
        gauge.getStyleClass().add("p2p-gauge");
        size(gauge, width, height);
        gauge.setMouseTransparent(true);
        return gauge;
    }

    private static Pane panel(double width, double height) {
        Pane panel = new Pane();
        panel.getStyleClass().add("p2p-panel");
        size(panel, width, height);
        Region highlight = new Region();
        highlight.getStyleClass().add("p2p-highlight");
        size(highlight, width - 4, 1);
        panel.getChildren().add(highlight);
        for (double[] corner : new double[][] {{8, 8}, {width - 12, 8}, {8, height - 16}, {width - 12, height - 16}}) {
            Circle rivet = new Circle(corner[0], corner[1], 2, Color.web("#8a6a4a"));
            rivet.setMouseTransparent(true);
            panel.getChildren().add(rivet);
        }
        return panel;
    }

    private String controlsText() {
        return KeyText.of(keys.keyFor(GameCommand.LEFT)) + " " + KeyText.of(keys.keyFor(GameCommand.RIGHT)) + " 이동  "
                + KeyText.of(keys.keyFor(GameCommand.ROTATE)) + " 회전  "
                + KeyText.of(keys.keyFor(GameCommand.DOWN)) + " 내리기  "
                + "SPACE 바로 내리기\nESC 설정·기권 (게임은 계속 진행)";
    }

    // ---- 입력과 진행 ----

    /** 결과 화면에서 버튼을 누르거나 Enter. 끊겼으면 첫 화면, 아니면 대기실. */
    private void leave() {
        if (match.result().isEmpty()) return;
        timer.stop();
        if (match.disconnected()) onLeaveAfterDisconnect.run();
        else onBackToLobby.run();
    }

    private void onKeyPressed(KeyEvent event) {
        // 설정 창이 열려 있으면 키는 창이 처리한다(방향키는 항목 이동, ESC는 닫기). 블록 조작은 하지 않는다.
        if (menu != null) return;
        if (match.result().isPresent()) {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                leave();
                event.consume();
            }
            return;
        }
        if (event.getCode() == KeyCode.ESCAPE) {
            openMenu();
            event.consume();
            return;
        }
        boolean modified = event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown();
        if (match.requestDemo(GameKeyInput.demoShortcut(event.getCode(), modified))) {
            redraw();
            event.consume();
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
        if (match.result().isEmpty() && menu == null) {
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

    // ---- ESC 설정 창과 기권 ----

    /** 게임을 멈추지 않고 설정 창을 띄운다. 누르고 있던 키는 놓은 것으로 본다. */
    private void openMenu() {
        held.clear();
        repeatAfterMs.clear();
        menu = new P2pSettingsPane(settings, onDisplayModeChanged, this::closeMenu, this::forfeit);
        menu.setPrefSize(portrait ? 640 : 960, portrait ? 900 : 640);
        menuLayer.getChildren().setAll(menu);
        menu.requestFocus();
    }

    /** 설정 창을 닫고, 창에서 바꾼 조작 키·색맹 모드를 바로 적용한다. */
    void closeMenu() {
        if (menu == null) return;
        menu.discardChanges();
        menuLayer.getChildren().clear();
        menu = null;
        held.clear();
        repeatAfterMs.clear();
        keys = settings.getKeyBindings();
        match.configureDemo(settings.isDemoMode());
        controls.setText(controlsText());
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        redraw();
        if (overlayShown && !overlayButtons.isEmpty()) overlayButtons.get(0).requestFocus();
        else requestFocus();
    }

    /** 설정 창의 [기권하기]: 확인 없이 기권하고 바로 대기실로 간다. 그 사이 결과가 나왔으면 결과 화면을 보여 준다. */
    private void forfeit() {
        closeMenu();
        if (!match.forfeit()) return;
        timer.stop();
        onBackToLobby.run();
    }

    /** 설정 창이 열려 있는지. */
    boolean menuOpen() {
        return menu != null;
    }

    // ---- 그리기 ----

    /** 현재 상태로 다시 그린다. */
    public void redraw() {
        GameSnapshot mine = match.mySnapshot();
        renderer.drawBoard(boards[0], mine);
        renderer.drawNext(next, mine);
        renderer.drawPendingAttack(pendingAttack, mine.pendingAttack());
        scores[0].setText(scoreText(mine));
        portraitScore.setText(String.format("%06d", mine.score()));
        portraitLines.setText(String.valueOf(mine.totalClearedLines()));
        int pending = Math.min(AttackLines.MAX_PENDING_LINES, mine.pendingAttack().size());
        portraitPending.setText(pending + "줄  받은 공격");
        setGauge(0, mine);
        match.opponentSnapshot().ifPresentOrElse(snapshot -> {
            renderer.drawBoard(boards[1], snapshot);
            scores[1].setText(scoreText(snapshot));
            setGauge(1, snapshot);
            waitingOpponent.setText("");
            waitingOpponent.setVisible(false);
        }, this::drawWaitingOpponent);
        drawClock();
        drawLatency();
        Optional<P2pMatch.Outcome> outcome = match.outcome();
        // 설정 창이 열린 채로 결과가 나오면 창을 닫고 결과를 보여 준다.
        if (outcome.isPresent() && menu != null) closeMenu();
        if (outcome.isPresent() && !overlayShown) {
            overlayShown = true;
            showOutcome(outcome.get(), match.result().orElseThrow());
        }
    }

    private static String scoreText(GameSnapshot snapshot) {
        return "점수 " + String.format("%06d", snapshot.score()) + "  ·  삭제 " + snapshot.totalClearedLines() + "줄";
    }

    private void setGauge(int index, GameSnapshot snapshot) {
        double[] x = gaugeX, y = gaugeY, width = gaugeWidth;
        int pending = Math.min(AttackLines.MAX_PENDING_LINES, snapshot.pendingAttack().size());
        double height = gaugeInner[index] * pending / AttackLines.MAX_PENDING_LINES;
        size(gaugeFill[index], width[index] - 4, height);
        at(gaugeFill[index], x[index] + 1.5, y[index] + 1.5 + gaugeInner[index] - height);
    }

    private void drawWaitingOpponent() {
        GraphicsContext g = boards[1].getGraphicsContext2D();
        g.setFill(Color.web("#120C0A"));
        g.fillRect(0, 0, boards[1].getWidth(), boards[1].getHeight());
        scores[1].setText("점수 --  ·  삭제 --줄");
        size(gaugeFill[1], 8, 0);
        waitingOpponent.setText("상대 화면을 기다리는 중");
        waitingOpponent.setVisible(true);
    }

    private void drawClock() {
        if (match.waitingForResult()) {
            clockCaption.setText("결과 확인 중…");
            return;
        }
        long remaining = match.remainingTimeMs();
        if (remaining < 0) {
            clockCaption.setText("시간 제한 없음");
            clock.setText("--:--");
        } else {
            long seconds = (remaining + 999) / 1000;
            clockCaption.setText("남은 시간");
            clock.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
        }
        // 세로 시안에는 시계 자리가 없으므로, 시간제한일 때만 HOLD 자리(오른쪽 위)에 남은 시간을 보여 준다.
        boolean timed = portrait && remaining >= 0;
        portraitClockCap.setVisible(timed);
        portraitClock.setVisible(timed);
        portraitClockCap.setText("남은 시간");
        portraitClock.setText(clock.getText());
    }

    private void drawLatency() {
        long latency = match.latencyMs();
        latencyChip.setText("● 지연 " + (latency < 0 ? "--" : latency) + "ms");
        boolean lagging = match.lagging();
        latencyChip.getStyleClass().removeAll("p2p-latency-ok", "p2p-latency-lag");
        latencyChip.getStyleClass().add(lagging ? "p2p-latency-lag" : "p2p-latency-ok");
        lagBox.setVisible(lagging);
        lagWarning.setVisible(lagging);
    }

    // ---- 결과·끊김 창 ----

    private void showOutcome(P2pMatch.Outcome outcome, VersusResult result) {
        overlayDim.setVisible(true);
        overlayButtons.clear();
        Pane panel;
        if (outcome == P2pMatch.Outcome.DISCONNECTED) {
            panel = panel(460, 300);
            Label title = new Label("연결 끊김");
            title.getStyleClass().add("p2p-disconnect-title");
            title.setStyle(DISPLAY_FONT);
            title.setPrefWidth(456);
            title.setAlignment(Pos.CENTER);
            at(title, 0, 34);
            Label line = new Label(resultText(outcome, result));
            line.getStyleClass().add("p2p-disconnect-line");
            line.setPrefWidth(456);
            line.setAlignment(Pos.CENTER);
            at(line, 0, 104);
            Label sub = new Label("무응답 5초가 지나면 끊김으로 판단합니다.");
            sub.getStyleClass().add("p2p-note");
            sub.setPrefWidth(456);
            sub.setAlignment(Pos.CENTER);
            at(sub, 0, 134);
            Button leave = button("▶ 처음 화면으로", 380, 52, 22);
            leave.getStyleClass().add("p2p-primary");
            at(leave, 38, 200);
            panel.getChildren().addAll(title, line, sub, leave);
            overlayIsDisconnect = true;
            overlayButtons.add(leave);
        } else {
            panel = panel(500, 420);
            Label title = new Label(resultText(outcome, result));
            title.getStyleClass().addAll("p2p-result-title", outcome == P2pMatch.Outcome.WIN ? "p2p-result-win" : "p2p-result-other");
            title.setStyle(DISPLAY_FONT);
            title.setPrefWidth(496);
            title.setAlignment(Pos.CENTER);
            at(title, 0, 52);
            panel.getChildren().add(title);
            if (result.reason() == VersusResult.Reason.FORFEIT) {
                Label reason = new Label(outcome == P2pMatch.Outcome.WIN ? "상대가 기권했습니다." : "기권했습니다.");
                reason.getStyleClass().add("p2p-note");
                reason.setPrefWidth(496);
                reason.setAlignment(Pos.CENTER);
                at(reason, 0, 124);
                panel.getChildren().add(reason);
            }
            String[] names = {match.role() == P2pRole.SERVER ? "나 (서버)" : "나 (클라이언트)",
                match.role() == P2pRole.SERVER ? "상대 (클라이언트)" : "상대 (서버)"};
            GameSnapshot[] snapshots = {match.mySnapshot(), match.opponentSnapshot().orElse(match.mySnapshot())};
            for (int i = 0; i < 2; i++) {
                boolean mineWins = outcome == P2pMatch.Outcome.WIN;
                boolean highlight = i == 0 ? mineWins : outcome == P2pMatch.Outcome.LOSE;
                Pane row = new Pane();
                row.getStyleClass().addAll("p2p-result-row", highlight ? "p2p-row-win" : "p2p-row-other");
                size(row, 440, 60);
                at(row, 28, 160 + 72 * i);
                Label name = new Label(names[i]);
                name.getStyleClass().add("p2p-result-name");
                name.setStyle(DISPLAY_FONT);
                at(name, 16, 17);
                Label detail = new Label(scoreText(snapshots[i]));
                detail.getStyleClass().add("p2p-result-detail");
                at(detail, 200, 20);
                row.getChildren().addAll(name, detail);
                panel.getChildren().add(row);
            }
            Label note = new Label("패배 시 '패배', 같은 점수면 '무승부'로 표시 · 상대가 아직 결과 화면이면 대기실에서 '돌아오는 중'");
            note.getStyleClass().add("p2p-note");
            note.setWrapText(true);
            note.setPrefWidth(440);
            at(note, 28, 308);
            Button lobby = button("▶ 대기실로", 212, 48, 20);
            lobby.getStyleClass().add("p2p-primary");
            at(lobby, 28, 354);
            Button start = button("처음 화면으로", 212, 48, 20);
            at(start, 256, 354);
            start.setOnAction(event -> { timer.stop(); onLeaveAfterDisconnect.run(); });
            panel.getChildren().addAll(note, lobby, start);
            overlayIsDisconnect = false;
            overlayButtons.add(lobby);
            overlayButtons.add(start);
        }
        overlayPanel = panel;
        positionOverlay();
        overlay.getChildren().setAll(panel);
        overlayButtons.get(0).requestFocus();
    }

    private Button button(String text, double width, double height, double fontSize) {
        Button button = new Button(text);
        button.getStyleClass().add("p2p-button");
        button.setStyle(DISPLAY_FONT);
        button.getStyleClass().add(fontSize > 20 ? "p2p-large" : "p2p-medium");
        size(button, width, height);
        button.setOnAction(event -> leave());
        return button;
    }

    static String resultText(P2pMatch.Outcome outcome, VersusResult result) {
        return switch (outcome) {
            case WIN -> "승리!";
            case LOSE -> "패배";
            case DRAW -> "무승부";
            case DISCONNECTED -> "상대와의 연결이 끊겼습니다.";
        };
    }

    // ---- 배치 도우미 ----

    private static void center(Label label, double y) {
        label.setPrefWidth(196);
        label.setAlignment(Pos.TOP_CENTER);
        at(label, 0, y);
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
