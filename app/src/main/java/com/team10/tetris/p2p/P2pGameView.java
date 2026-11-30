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
import com.team10.tetris.ui.FinishClip;
import com.team10.tetris.ui.MediaFinishClip;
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
    private final com.team10.tetris.chat.ChatPanel chat;
    private final com.team10.tetris.chat.ChatSession chatSession;
    private final Label myNameLabel, peerNameLabel;
    private final Canvas[] boards = {new Canvas(240, 480), new Canvas(160, 320)};
    private final com.team10.tetris.ui.ScreenShake shake = new com.team10.tetris.ui.ScreenShake();
    private final com.team10.tetris.ui.GlowPulse glow = new com.team10.tetris.ui.GlowPulse();
    private final com.team10.tetris.ui.ScreenShake theirShake = new com.team10.tetris.ui.ScreenShake();
    private final com.team10.tetris.ui.GlowPulse theirGlow = new com.team10.tetris.ui.GlowPulse();
    private boolean theirWasClearingFour, theirSawFour;
    private java.util.function.BooleanSupplier screenShake = () -> true;
    private int theirSeenCleared = -1;
    private int seenLandings = -1, seenCleared = -1;
    private final com.team10.tetris.ui.CharacterCutIn character = new com.team10.tetris.ui.CharacterCutIn(null);
    private final com.team10.tetris.ui.AttackFx attackFx = new com.team10.tetris.ui.AttackFx();
    private int seenSentAttack, seenReceivedAttack;
    private java.util.function.IntSupplier attackVolume = () -> 100;
    private java.util.function.IntSupplier effectVolume = () -> 100;
    private final com.team10.tetris.audio.LandingSound landingSound = new com.team10.tetris.audio.LandingSound(() -> effectVolume.getAsInt());
    private final com.team10.tetris.ui.ClearBanner clearBanner = new com.team10.tetris.ui.ClearBanner(130, 190, 240);
    private final Canvas next = new Canvas(84, 84);
    private final Canvas hold = new Canvas(84, 84);
    private final Region[] gaugeFill = {new Region(), new Region()};
    private final double[] gaugeInner = {497, 337};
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
    private java.util.function.Consumer<P2pMatch.Outcome> onOutcome = outcome -> { };
    private java.util.function.IntConsumer onFinalScore = score -> { };
    private boolean outcomeReported;
    private boolean overlayShown;
    private DesignStage designStage;
    private Pane gameLayer, overlayPanel;
    private boolean portrait, orientationApplied;
    /** 가로 배치의 위치 기록. 세로 배치를 걷어낼 때 돌려놓는다. */
    private final Map<Node, double[]> landscapeSpots = new java.util.LinkedHashMap<>();
    private Label myNameRef, peerNameRef, noteRef;
    private Region myFrameRef, peerFrameRef, myGaugeRef, peerGaugeRef;
    private Pane nextPanelRef, holdPanelRef, centerPanelRef;
    // 세로 시안(Final v2 V3-P)에서만 보이는 부품: 큰 점수·줄 수·방식 줄, 남은 시간, 받을 공격 그림 카드
    private final Label portraitScore = new Label(), portraitSub = new Label(), portraitClock = new Label();
    private final Label pendingCount = new Label();
    private final Canvas pendingCanvas = new Canvas(120, 120);
    private Pane pendingPanel;
    private boolean overlayIsDisconnect;
    private FinishClip finishClip;

    public P2pGameView(P2pMatch match, BoardRenderer renderer, GameKeyBindings keys,
            Runnable onBackToLobby, Runnable onLeaveAfterDisconnect) {
        this(match, renderer, keys, onBackToLobby, onLeaveAfterDisconnect, null);
    }

    /** @param chatSession 있으면 아래쪽에 채팅을 둔다. Enter로 입력을 열고 F1~F6으로 이모티콘을 보낸다 */
    public P2pGameView(P2pMatch match, BoardRenderer renderer, GameKeyBindings keys,
            Runnable onBackToLobby, Runnable onLeaveAfterDisconnect, com.team10.tetris.chat.ChatSession chatSession) {
        this(match, renderer, keys, null, null, onBackToLobby, onLeaveAfterDisconnect, chatSession);
    }

    /**
     * main(#201)과 같은 모양: 설정을 받으면 게임 중 ESC 설정 창·기권을 쓴다. 채팅 없음.
     * @param settings              조작 키·색맹 모드를 읽고, ESC 설정 창에서 바꾼다
     * @param onDisplayModeChanged  설정 창에서 화면 모드를 바꿨을 때 창에 적용하는 방법
     * @param onBackToLobby         결과 화면에서 [대기실로], 또는 기권했을 때
     * @param onLeaveAfterDisconnect 연결이 끊겼거나 결과 화면에서 [처음 화면으로]
     */
    public P2pGameView(P2pMatch match, BoardRenderer renderer, GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged, Runnable onBackToLobby, Runnable onLeaveAfterDisconnect) {
        this(match, renderer, settings, onDisplayModeChanged, onBackToLobby, onLeaveAfterDisconnect, null);
    }

    /** 설정(ESC 설정 창)과 채팅을 함께 쓴다. P2P 게임 화면의 기본 모양. */
    public P2pGameView(P2pMatch match, BoardRenderer renderer, GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged, Runnable onBackToLobby, Runnable onLeaveAfterDisconnect,
            com.team10.tetris.chat.ChatSession chatSession) {
        this(match, renderer, Objects.requireNonNull(settings).getKeyBindings(), settings,
                Objects.requireNonNull(onDisplayModeChanged), onBackToLobby, onLeaveAfterDisconnect, chatSession);
    }

    /** settings가 null이면 ESC 설정 창 없이 예전처럼 동작한다(조작 키는 keys). */
    private P2pGameView(P2pMatch match, BoardRenderer renderer, GameKeyBindings keys, GameSettings settings,
            Consumer<DisplayMode> onDisplayModeChanged, Runnable onBackToLobby, Runnable onLeaveAfterDisconnect,
            com.team10.tetris.chat.ChatSession chatSession) {
        this.match = Objects.requireNonNull(match);
        this.chatSession = chatSession;
        this.chat = chatSession == null ? null : com.team10.tetris.chat.ChatPanel.game(chatSession, this::requestFocus);
        this.renderer = Objects.requireNonNull(renderer);
        this.settings = settings;
        this.onDisplayModeChanged = onDisplayModeChanged;
        this.keys = Objects.requireNonNull(keys);
        if (settings != null) renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        this.onBackToLobby = Objects.requireNonNull(onBackToLobby);
        this.onLeaveAfterDisconnect = Objects.requireNonNull(onLeaveAfterDisconnect);
        AppFonts.apply(this);
        getStyleClass().add("p2p-game");
        getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/p2p-game.css")).toExternalForm());

        List<Node> nodes = new ArrayList<>();
        Label myName = myNameLabel = at(display(new Label(playerName(true)), "p2p-name"), 120, 24);
        Label peerName = peerNameLabel = at(display(new Label(playerName(false)), "p2p-name"), 640, 24);
        peerName.getStyleClass().add("p2p-name-peer");
        scores[0].getStyleClass().add("p2p-score");
        scores[1].getStyleClass().add("p2p-score");
        at(scores[0], 120, 52);
        at(scores[1], 640, 48);
        Region myFrame = frame(120, 80, 260, 500);
        at(boards[0], 130, 90);
        Region peerFrame = frame(640, 80, 180, 340);
        at(boards[1], 650, 90);
        waitingOpponent.getStyleClass().add("p2p-waiting");
        waitingOpponent.setPrefWidth(160);
        waitingOpponent.setAlignment(Pos.CENTER);
        waitingOpponent.setWrapText(true);
        at(waitingOpponent, 650, 120);
        Pane nextPanel = sidePanel("NEXT", next, 10, 80);
        Pane holdPanel = sidePanel("HOLD", hold, 10, 240);
        Region myGauge = gauge(388, 80, 16, 500);
        Region peerGauge = gauge(824, 80, 12, 340);
        for (int i = 0; i < 2; i++) {
            Region fill = gaugeFill[i];
            fill.getStyleClass().add("p2p-gauge-fill");
            fill.setMouseTransparent(true);
        }
        Pane centerPanel = centerPanel();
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
        // ESC 안내 줄이 더해지면 조작 안내를 한 줄만큼 올려, 아래 안내 문구·채팅 칸과 겹치지 않게 한다.
        at(controls, 640, settings == null ? 448 : 430);
        Label note = new Label("내 화면은 내 엔진, 상대 화면은 받은 스냅샷을 그립니다.");
        note.getStyleClass().add("p2p-note");
        at(note, 640, 480);
        nodes.addAll(List.of(myName, peerName, scores[0], scores[1], myFrame, boards[0], peerFrame, boards[1], clearBanner, waitingOpponent,
                nextPanel, holdPanel, myGauge, gaugeFill[0], peerGauge, gaugeFill[1], centerPanel, latencyChip, lagBox,
                lagWarning, controls, note, attackFx));
        seenSentAttack = match.sentAttackSeq();
        seenReceivedAttack = match.receivedAttackSeq();
        if (chat != null) nodes.add(at(chat, 412, 506));
        myNameRef = myName;
        peerNameRef = peerName;
        noteRef = note;
        myFrameRef = myFrame;
        peerFrameRef = peerFrame;
        myGaugeRef = myGauge;
        peerGaugeRef = peerGauge;
        nextPanelRef = nextPanel;
        holdPanelRef = holdPanel;
        centerPanelRef = centerPanel;
        nodes.add(pendingPanel = pendingCard());
        pendingPanel.setVisible(false);
        portraitScore.getStyleClass().add("p2p-portrait-score");
        portraitScore.setStyle("-fx-font-family: '" + AppFonts.NUMERIC_FAMILY + "';");
        portraitSub.getStyleClass().add("p2p-portrait-dim");
        portraitClock.getStyleClass().add("p2p-portrait-dim");
        for (Label label : new Label[] {portraitScore, portraitSub, portraitClock}) {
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
        DesignStage stage = new DesignStage();
        stage.fullBleed(sky);
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        gameLayer = stage.layer(nodes.toArray(new Node[0]));
        character.layoutForBattle(false);
        character.setVolumeSupplier(() -> effectVolume.getAsInt());
        if (settings != null) setCharacterSkin(com.team10.tetris.shop.SkinCatalog.of(settings.getProfile()));
        stage.clippedLayer(character).setMouseTransparent(true);
        stage.fullBleed(overlayDim);
        // 맨 위 층이 빈 곳에서 마우스를 가로채면 아래 채팅 버튼(끄기·이모티콘·보내기)을 누를 수 없다.
        stage.layer(overlay).setPickOnBounds(false);
        stage.layer(menuLayer).setPickOnBounds(false);
        designStage = stage;
        setFinishClip(MediaFinishClip.loadIfPresent());
        setCenter(stage);
        // 창이 세로(너비 < 높이)로 바뀌면 Final v2 세로 시안(V3-P·I-P19, 640×900) 배치로 다시 놓는다.
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) -> applyOrientation();
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);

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
                character.dismiss();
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

    /** 세로 시안의 「받을 공격」 카드: 제목, 「3 / 10줄」, 10×10 그림. */
    private Pane pendingCard() {
        Pane panel = panel(252, 177);
        Label title = at(new Label("받을 공격"), 14, 12);
        title.getStyleClass().add("p2p-caption-small");
        pendingCount.getStyleClass().add("p2p-pending-count");
        pendingCount.setStyle(DISPLAY_FONT);
        pendingCount.setPrefWidth(120);
        pendingCount.setAlignment(Pos.CENTER_RIGHT);
        at(pendingCount, 118, 8);
        at(pendingCanvas, 66, 40);
        panel.getChildren().addAll(title, pendingCount, pendingCanvas);
        return at(panel, 364, 270);
    }

    // ---- 가로(960×640)와 세로(Final v2 V3-P, 640×900) 배치 ----

    /** 위쪽 왼쪽 모서리가 (x, y)에 오도록 배율을 주고 옮긴다(배율은 가운데 기준이라 보정). */
    private static void spot(Node node, double x, double y, double scale, double width, double height) {
        node.setScaleX(scale);
        node.setScaleY(scale);
        node.setLayoutX(x - width * (1 - scale) / 2);
        node.setLayoutY(y - height * (1 - scale) / 2);
    }

    private void applyOrientation() {
        boolean wantPortrait = getWidth() > 0 && getWidth() < getHeight();
        if (orientationApplied && wantPortrait == portrait) return;
        if (landscapeSpots.isEmpty()) {
            List<Node> movable = new ArrayList<>(List.of(myNameRef, peerNameRef, scores[0], scores[1], myFrameRef,
                    boards[0], peerFrameRef, boards[1], clearBanner, waitingOpponent, nextPanelRef, holdPanelRef,
                    centerPanelRef, latencyChip, lagBox, lagWarning, controls, noteRef));
            if (chat != null) movable.add(chat);
            for (Node node : movable) landscapeSpots.put(node, new double[] {node.getLayoutX(), node.getLayoutY()});
        }
        orientationApplied = true;
        portrait = wantPortrait;
        double width = portrait ? 640 : 960, height = portrait ? 900 : 640;
        designStage.setDesignSize(width, height);
        overlay.setPrefSize(width, height);
        menuLayer.setPrefSize(width, height);
        if (menu != null) menu.setPrefSize(width, height);
        // 먼저 가로 배치로 돌려 놓고, 세로이면 시안 자리로 옮긴다.
        landscapeSpots.forEach((node, spot) -> {
            node.setScaleX(1);
            node.setScaleY(1);
            node.relocate(spot[0], spot[1]);
        });
        size(myFrameRef, 260, 500);
        size(peerFrameRef, 180, 340);
        size(lagBox, 200, 96);
        lagWarning.setWrapText(false);
        lagWarning.setPrefWidth(Region.USE_COMPUTED_SIZE);
        waitingOpponent.setPrefWidth(160);
        controls.setWrapText(false);
        controls.setPrefWidth(Region.USE_COMPUTED_SIZE);
        centerPanelRef.setVisible(true);
        myGaugeRef.setVisible(true);
        peerGaugeRef.setVisible(true);
        gaugeFill[0].setVisible(true);
        gaugeFill[1].setVisible(true);
        scores[0].setVisible(true);
        noteRef.setVisible(true);
        pendingPanel.setVisible(false);
        for (Label label : new Label[] {portraitScore, portraitSub, portraitClock}) label.setVisible(false);
        if (portrait) layoutPortrait();
        positionOverlay();
        redraw();
    }

    /**
     * 세로 시안(V3-P): 왼쪽에 큰 내 보드, 오른쪽 열에 NEXT·HOLD(HOLD 자리는 새 디자인 확정 전 임시), 받을 공격 카드, 상대 보드.
     * 보드는 1.25배(300×600), 상대 보드는 0.95배다. 채팅이 있으면 아래에 592폭으로 놓는다.
     */
    private void layoutPortrait() {
        at(myNameRef, 24, 14);
        scores[0].setVisible(false);
        centerPanelRef.setVisible(false);
        for (Region hidden : new Region[] {myGaugeRef, peerGaugeRef, gaugeFill[0], gaugeFill[1]}) hidden.setVisible(false);
        at(portraitScore, 24, 30);
        at(portraitSub, 24, 78);
        at(portraitClock, 250, 78);
        for (Label label : new Label[] {portraitScore, portraitSub, portraitClock}) label.setVisible(true);
        at(latencyChip, 516, 20);
        size(lagBox, 252, 44);
        at(lagBox, 364, 62);
        lagWarning.setWrapText(true);
        lagWarning.setPrefWidth(236);
        at(lagWarning, 372, 66);
        // 내 보드: 324×624 틀 안에 300×600 칸
        size(myFrameRef, 324, 624);
        at(myFrameRef, 24, 110);
        spot(boards[0], 36, 122, 1.25, 240, 480);
        spot(clearBanner, 36 + (300 - 240) / 2.0, 330, 1.0, 240, 40);
        at(nextPanelRef, 364, 110);
        at(holdPanelRef, 476, 110);
        pendingPanel.setVisible(true);
        // 상대 보드
        at(peerNameRef, 364, 452);
        at(scores[1], 364, 474);
        spot(peerFrameRef, 364, 496, 0.95, 180, 340);
        spot(boards[1], 364 + 10 * 0.95, 496 + 10 * 0.95, 0.95, 160, 320);
        waitingOpponent.setPrefWidth(150);
        at(waitingOpponent, 364 + 10 * 0.95 + 5, 560);
        controls.setWrapText(true);
        controls.setPrefWidth(560);
        at(controls, 24, 880);
        noteRef.setVisible(false);
        if (chat != null) at(chat, 24, 744);
    }

    /** 승패가 정해진 순간 한 번만 결과를 전달한다(도전과제 기록용). */
    public void setOnOutcome(java.util.function.Consumer<P2pMatch.Outcome> onOutcome) {
        this.onOutcome = Objects.requireNonNull(onOutcome);
    }

    /** 결과가 정해질 때 내 최종 점수를 한 번 전달한다(상점 점수 적립용). 승패와 상관없이 낸다. */
    public void setOnFinalScore(java.util.function.IntConsumer onFinalScore) {
        this.onFinalScore = Objects.requireNonNull(onFinalScore);
    }

    private Pane sidePanel(String title, Canvas canvas, double x, double y) {
        Pane panel = panel(100, 150);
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
                + KeyText.of(keys.keyFor(GameCommand.HARD_DROP)) + " 바로 내리기  "
                + KeyText.of(keys.keyFor(GameCommand.HOLD)) + " 보관"
                + (settings == null ? "" : "\nESC 설정·기권 (게임은 계속 진행)");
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
        if (chat != null && match.result().isEmpty() && !(finishClip != null && finishClip.playing()) && handleChatKey(event)) return;
        if (finishClip != null && finishClip.playing()) {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.ESCAPE || event.getCode() == KeyCode.SPACE) finishClip.skip();
            event.consume();
            return;
        }
        if (match.result().isPresent()) {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                leave();
                event.consume();
            }
            return;
        }
        if (settings != null && event.getCode() == KeyCode.ESCAPE) { // 설정이 있을 때만 ESC 설정 창(#201)
            openMenu();
            event.consume();
            return;
        }
        Optional<GameCommand> command = commandFor(event);
        if (command.isEmpty()) return;
        if (held.add(event.getCode())) {
            match.handle(command.get());
            if (command.get() != GameCommand.HARD_DROP && command.get() != GameCommand.ROTATE
                    && command.get() != GameCommand.HOLD) {
                repeatAfterMs.put(event.getCode(), FIRST_REPEAT_MS);
            }
        }
        redraw();
        event.consume();
    }

    /** 채팅 키 처리. 입력 중이면 글자는 입력칸에 맡기고 게임 조작은 막는다. 이 화면이 처리했으면 true. */
    private boolean handleChatKey(KeyEvent event) {
        KeyCode code = event.getCode();
        if (chat.isTyping()) {
            if (code == KeyCode.ESCAPE) {
                chat.close();
                event.consume();
            }
            return true; // Enter는 입력칸이 보내고, 나머지 키는 입력칸이 받는다
        }
        int emoji = com.team10.tetris.chat.ChatPanel.emojiIndexOf(code);
        if (emoji >= 0) {
            chat.sendEmoji(emoji);
            event.consume();
            return true;
        }
        if (code == KeyCode.ENTER) {
            held.clear();
            repeatAfterMs.clear();
            chat.open();
            event.consume();
            return true;
        }
        return false;
    }

    private Optional<GameCommand> commandFor(KeyEvent event) {
        boolean modifier = event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown();
        return GameKeyInput.resolve(event.getCode(), modifier, keys, false)
                .filter(GameKeyInput.Action.Command.class::isInstance)
                .map(action -> ((GameKeyInput.Action.Command) action).command());
    }

    /** 한 프레임: 경과 시간 진행과 누르고 있는 키 반복. */
    void advanceFrame(int elapsedMs) {
        character.advance(elapsedMs);
        match.advance(elapsedMs);
        shake.advance(elapsedMs);
        glow.advance(elapsedMs);
        theirShake.advance(elapsedMs);
        theirGlow.advance(elapsedMs);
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

    /** 시연용: 4줄 이상 지우는 블록이 내려앉으면 크게 흔들고, 4줄 이상 사라지면 오래 빛낸다. 일반 줄 삭제에는 연출이 없다. */
    private void detectTetrisEffects(GameSnapshot mine) {
        int landings = match.myLandingCount(), cleared = match.myTotalClearedLines();
        if (seenLandings >= 0 && landings != seenLandings && mine.clearingRows().size() >= 4)
            shake.start(com.team10.tetris.ui.ScreenShake.TETRIS_PX, com.team10.tetris.ui.ScreenShake.TETRIS_MS);
        if (seenCleared >= 0 && cleared - seenCleared >= 4) glow.startTetris();
        seenLandings = landings;
        seenCleared = cleared;
        boards[0].setTranslateY(screenShake.getAsBoolean() ? shake.offsetY() : 0);
        boards[0].setEffect(glow.active() ? new javafx.scene.effect.Glow(glow.level()) : null);
    }

    /** 「화면 흔들림」 설정을 알려 주는 곳. 꺼져 있으면 보드가 흔들리지 않고 빛만 난다. 기본은 켜짐. */
    public void setScreenShake(java.util.function.BooleanSupplier screenShake) {
        this.screenShake = Objects.requireNonNull(screenShake);
    }

    /** 착지음 음량(0~100)을 알려 주는 곳. 내 블록이 고정될 때만 소리가 난다. 기본은 100. */
    public void setEffectVolume(java.util.function.IntSupplier effectVolume) {
        this.effectVolume = Objects.requireNonNull(effectVolume);
    }

    public void setCharacterSkin(com.team10.tetris.shop.Skin skin) { character.useImage(skin.characterImage()); }

    /** 공격음 음량(0~100)을 알려 주는 곳. 설정과 연결한다. 기본은 100. */
    public void setAttackVolume(java.util.function.IntSupplier attackVolume) {
        this.attackVolume = Objects.requireNonNull(attackVolume);
    }

    /** 내가 보냈거나 받은 공격이 새로 생겼으면 연출과 효과음을 한 번 낸다. 같은 공격은 다시 내지 않는다. */
    private void showNewAttacks() {
        // 보드 캔버스가 놓인 자리를 그대로 쓴다(연출 층과 같은 시안 좌표). 레이아웃이 바뀌어도 빛줄기가 보드를 따라간다.
        var mineBounds = boards[0].getBoundsInParent();
        var theirBounds = boards[1].getBoundsInParent();
        javafx.geometry.Rectangle2D mine = new javafx.geometry.Rectangle2D(
                mineBounds.getMinX(), mineBounds.getMinY(), mineBounds.getWidth(), mineBounds.getHeight());
        javafx.geometry.Rectangle2D theirs = new javafx.geometry.Rectangle2D(
                theirBounds.getMinX(), theirBounds.getMinY(), theirBounds.getWidth(), theirBounds.getHeight());
        if (match.sentAttackSeq() != seenSentAttack) {
            seenSentAttack = match.sentAttackSeq();
            attackFx.fire(mine, theirs, match.sentAttackLines());
            com.team10.tetris.ui.AttackSound.play(attackVolume.getAsInt(), match.sentAttackLines(), true);
        }
        if (match.receivedAttackSeq() != seenReceivedAttack) {
            seenReceivedAttack = match.receivedAttackSeq();
            attackFx.fire(theirs, mine, match.receivedAttackLines());
            com.team10.tetris.ui.AttackSound.play(attackVolume.getAsInt(), match.receivedAttackLines(), false);
        }
    }

    /** 상대 보드도 같은 연출: 받은 화면에서 4줄 삭제가 막 시작되면 흔들고, 삭제 줄 수가 4 이상 늘면 빛낸다. 그 보드 안에서만. */
    private void detectTheirTetrisEffects(GameSnapshot theirs) {
        boolean clearingFour = theirs.clearingRows().size() >= 4;
        if (clearingFour && !theirWasClearingFour)
            theirShake.start(com.team10.tetris.ui.ScreenShake.TETRIS_PX, com.team10.tetris.ui.ScreenShake.TETRIS_MS);
        // 4줄 삭제가 실제로 시작된 화면을 본 뒤에 줄 수가 4 늘어야 빛낸다(전송 간격 사이에 2줄 삭제가 두 번 반영된 경우는 제외).
        if (clearingFour) theirSawFour = true;
        if (theirSeenCleared >= 0) {
            int delta = theirs.totalClearedLines() - theirSeenCleared;
            if (delta >= 4 && theirSawFour) theirGlow.startTetris();
            if (delta > 0) theirSawFour = false;
        }
        theirWasClearingFour = clearingFour;
        theirSeenCleared = theirs.totalClearedLines();
        boards[1].setTranslateY(screenShake.getAsBoolean() ? theirShake.offsetY() : 0);
        boards[1].setEffect(theirGlow.active() ? new javafx.scene.effect.Glow(theirGlow.level()) : null);
    }

    /** 「이름 (서버/클라이언트)」. 닉네임을 모르면 「나」·「상대」. */
    private String playerName(boolean mine) {
        boolean server = (match.role() == P2pRole.SERVER) == mine;
        String name = chatSession == null ? (mine ? "나" : "상대") : (mine ? chatSession.myName() : chatSession.peerName());
        return name + " (" + (server ? "서버" : "클라이언트") + ")";
    }

    /** 현재 상태로 다시 그린다. */
    public void redraw() {
        GameSnapshot mine = match.mySnapshot();
        if (match.result().isEmpty()) character.observeCleared(mine.totalClearedLines());
        else character.dismiss();
        myNameLabel.setText(playerName(true));
        peerNameLabel.setText(playerName(false));
        showNewAttacks();
        landingSound.observe(match.myLandingCount());
        clearBanner.update(match.myClearBannerSeq(), match.myClearBanner());
        detectTetrisEffects(mine);
        renderer.drawBoard(boards[0], mine);
        renderer.drawNext(next, mine);
        renderer.drawHold(hold, mine);
        scores[0].setText(scoreText(mine));
        renderer.drawPendingAttack(pendingCanvas, mine.pendingAttack());
        // 비어 있는 칸도 희미한 틀로 보여 10×10 그림이라는 걸 알 수 있게 한다(시안의 빈 칸).
        GraphicsContext pg = pendingCanvas.getGraphicsContext2D();
        pg.setStroke(Color.web("#3a2f26"));
        pg.setLineWidth(1);
        for (int r = 0; r < AttackLines.MAX_PENDING_LINES; r++) {
            for (int c = 0; c < 10; c++) pg.strokeRect(c * 12 + 0.5, r * 12 + 0.5, 10, 10);
        }
        pendingCount.setText(Math.min(AttackLines.MAX_PENDING_LINES, mine.pendingAttack().size()) + " / "
                + AttackLines.MAX_PENDING_LINES + "줄");
        portraitScore.setText(String.format("%06d", mine.score()));
        portraitSub.setText(mine.totalClearedLines() + "줄 · " + match.config().rule().label() + " · "
                + match.config().difficulty().toString().toUpperCase());
        setGauge(0, mine);
        match.opponentSnapshot().ifPresentOrElse(snapshot -> {
            detectTheirTetrisEffects(snapshot);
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
        if (outcome.isPresent() && !outcomeReported) {
            outcomeReported = true;
            onOutcome.accept(outcome.get());
            onFinalScore.accept(mine.score());
        }
        if (outcome.isPresent() && !overlayShown) {
            overlayShown = true;
            P2pMatch.Outcome value = outcome.get();
            boolean decided = value == P2pMatch.Outcome.WIN || value == P2pMatch.Outcome.LOSE;
            if (finishClip != null && decided) finishClip.play(() -> showOutcome(value, match.result().orElseThrow()));
            else showOutcome(value, match.result().orElseThrow());
        }
    }

    private static String scoreText(GameSnapshot snapshot) {
        return "점수 " + String.format("%06d", snapshot.score()) + "  ·  삭제 " + snapshot.totalClearedLines() + "줄";
    }

    private void setGauge(int index, GameSnapshot snapshot) {
        double[] x = {388, 824}, y = {80, 80}, width = {16, 12};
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
            portraitClock.setText("결과 확인 중…");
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
        portraitClock.setText(remaining < 0 ? "" : "남은 시간 " + clock.getText());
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

    /** 승패가 갈린 대전이 끝났을 때 결과 창 전에 재생할 영상. null이면 영상 없이 결과 창만 보여 준다. */
    public void setFinishClip(FinishClip clip) {
        if (finishClip != null) designStage.getChildren().remove(finishClip.view());
        finishClip = clip;
        if (clip != null) designStage.fullBleed(clip.view());
    }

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
            String[] names = {playerName(true), playerName(false)};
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
        com.team10.tetris.ui.GameView.applyV13Fonts(panel); // V13 6-2: 결과 제목·이름 글꼴
        overlayPanel = panel;
        positionOverlay();
        overlay.getChildren().setAll(panel);
        overlayButtons.get(0).requestFocus();
    }

    /** 결과 창을 시안 자리에 놓는다. 세로 창이면 게임 판을 감추고 640×900 시안, 가로면 960×640 시안. */
    private void positionOverlay() {
        if (overlayPanel == null) return;
        boolean portrait = getWidth() > 0 && getWidth() < getHeight();
        double width = portrait ? 640 : 960;
        double panelWidth = overlayPanel.getPrefWidth();
        at(overlayPanel, (width - panelWidth) / 2,
                overlayIsDisconnect ? (portrait ? 300 : 170) : (portrait ? 220 : 100));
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
