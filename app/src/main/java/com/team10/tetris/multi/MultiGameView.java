package com.team10.tetris.multi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.team10.tetris.chat.ChatFeed;
import com.team10.tetris.chat.ChatPanel;
import com.team10.tetris.game.GameCommand;
import com.team10.tetris.game.GameSnapshot;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.GameKeyInput;
import com.team10.tetris.multi.MultiMatch.AttackEvent;
import com.team10.tetris.multi.MultiProtocol.PlayerInfo;
import com.team10.tetris.multi.MultiProtocol.Standing;
import com.team10.tetris.settings.DisplayMode;
import com.team10.tetris.settings.GameSettings;
import com.team10.tetris.settings.P2pSettingsPane;
import com.team10.tetris.ui.AppFonts;
import com.team10.tetris.ui.BlockPalette;
import com.team10.tetris.ui.AttackFx;
import com.team10.tetris.ui.AttackSound;
import com.team10.tetris.ui.BattleDesign;
import com.team10.tetris.ui.ClearBanner;
import com.team10.tetris.ui.FinishClip;
import com.team10.tetris.ui.GlowPulse;
import com.team10.tetris.ui.ScreenShake;
import com.team10.tetris.ui.BoardRenderer;
import com.team10.tetris.ui.CanvasBoardRenderer;
import com.team10.tetris.ui.DesignStage;
import com.team10.tetris.ui.KeyText;

import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.effect.Glow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * 다인 대전 화면: 왼쪽 큰 내 보드, 가운데 시간·규칙 판, 오른쪽 위에 상대 보드 최대 3개와 아래에 공격 기록.
 * P2P 게임 화면(V12 Wall Siege E1~E4)과 같은 테마·배치 규칙을 쓴다(960x640 시안 좌표, 스크롤 없음).
 * 내가 막히면 결과가 나올 때까지 다른 사람의 경기를 보고, 결과가 나오면 순위표와 [대기실로] 버튼을 보여 준다.
 */
public final class MultiGameView extends BorderPane {

    private static final int FIRST_REPEAT_MS = 200;
    private static final int REPEAT_MS = 100;
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final double[] OPPONENT_X = {640, 744, 848};
    private static final int LOG_LINES = 4;

    private final MultiMatch match;
    private final BoardRenderer renderer;
    private GameKeyBindings keys;
    private GameSettings settings;
    private java.util.function.Consumer<DisplayMode> onDisplayModeChanged;
    private P2pSettingsPane menu;
    private final Pane menuLayer = new Pane();
    private final Runnable onBackToLobby;
    private final Runnable onLeave;
    private final Canvas myBoard = new Canvas(240, 480);
    private final Canvas myOverflow = CanvasBoardRenderer.overflowAbove(myBoard);
    private final com.team10.tetris.ui.CharacterCutIn character = new com.team10.tetris.ui.CharacterCutIn(null);
    private final Canvas next = new Canvas(84, 84);
    private final Canvas hold = new Canvas(84, 84);
    private final BattleDesign.Queue attackPreview = new BattleDesign.Queue();
    private final Label myScore = new Label();
    private final Label myOut = new Label();
    private final Label incoming = new Label();
    private final Label clockCaption = new Label(), clock = new Label();
    private final Label latencyChip = new Label();
    private final Label lagWarning = new Label("연결이 느립니다.\n네트워크 상태를 확인하세요.");
    private final Region lagBox = new Region();
    private final List<Opponent> opponents = new ArrayList<>();
    private final List<Label> logLines = new ArrayList<>();
    private final Region overlayDim = new Region();
    private final Pane overlay = new Pane();
    private final List<Button> overlayButtons = new ArrayList<>();
    private final Set<KeyCode> held = new HashSet<>();
    private final Map<KeyCode, Integer> repeatAfterMs = new HashMap<>();
    private final AnimationTimer timer;
    /** 있으면 오른쪽 아래에 채팅을 둔다. Enter(또는 안내 글 클릭)로 입력을 열고 F1~F6으로 이모티콘을 보낸다. */
    private final ChatPanel chat;
    private boolean overlayShown;
    private FinishClip finishClip;
    private boolean leaving;
    private final ScreenShake shake = new ScreenShake();
    private final GlowPulse glow = new GlowPulse();
    private final AttackFx attackFx = new AttackFx();
    private final ClearBanner clearBanner = new ClearBanner(0, 0, 240);
    private int seenLandings = -1, seenCleared = -1;
    private long seenAttack;
    private java.util.function.BooleanSupplier screenShake = () -> true;
    private java.util.function.IntSupplier attackVolume = () -> 100;
    private DesignStage designStage;
    private boolean portrait, orientationApplied;
    /** 가로 배치의 위치 기록. 세로 배치를 걷어낼 때 돌려놓는다. */
    private final Map<Node, double[]> landscapeSpots = new java.util.LinkedHashMap<>();
    private Label nameLabel, controlsLabel, noteLabel;
    private Region myFrame;
    private Pane nextPanel, holdPanel, centerPanel, logPanel, overlayPanel;
    private boolean overlayIsDisconnect;
    // 세로 시안(I-P23)에서만 보이는 글자: SCORE·LINES 따로, 방식 줄, 남은 시간, 생존 인원
    private final Label portraitScoreCap = new Label("SCORE"), portraitScore = new Label();
    private final Label portraitLinesCap = new Label("LINES"), portraitLines = new Label();
    private final Label portraitMode = new Label(), portraitClock = new Label(), portraitAlive = new Label();

    /** 상대 한 명의 작은 보드. */
    private record Opponent(int id, Label name, Canvas board, Canvas overflow, Region frame, Label score, Label pending, Label out, Label attacked) {
    }

    private java.util.function.IntSupplier effectVolume = () -> 100;
    private final com.team10.tetris.audio.LandingSound landingSound = new com.team10.tetris.audio.LandingSound(() -> effectVolume.getAsInt());

    /** 착지음 음량(0~100)을 알려 주는 곳. 내 블록이 고정될 때만 소리가 난다. 기본은 100. */
    public void setEffectVolume(java.util.function.IntSupplier effectVolume) {
        this.effectVolume = Objects.requireNonNull(effectVolume);
    }

    public void setScreenShake(java.util.function.BooleanSupplier enabled) {
        screenShake = Objects.requireNonNull(enabled);
    }

    public void setAttackVolume(java.util.function.IntSupplier volume) {
        attackVolume = Objects.requireNonNull(volume);
    }

    public void setFinishClip(FinishClip clip) {
        finishClip = clip;
        if (clip != null) {
            designStage.fullBleed(clip.view());
            clip.view().setMouseTransparent(false);
        }
    }

    public MultiGameView(MultiMatch match, BoardRenderer renderer, GameKeyBindings keys,
            Runnable onBackToLobby, Runnable onLeave) {
        this(match, renderer, keys, onBackToLobby, onLeave, null);
    }

    public MultiGameView(MultiMatch match, BoardRenderer renderer, GameKeyBindings keys,
            Runnable onBackToLobby, Runnable onLeave, ChatFeed chatFeed) {
        myBoard.setId("multi-my-board");
        this.chat = chatFeed == null ? null : ChatPanel.compact(chatFeed, this::requestFocus);
        this.match = Objects.requireNonNull(match);
        this.renderer = Objects.requireNonNull(renderer);
        this.keys = Objects.requireNonNull(keys);
        this.onBackToLobby = Objects.requireNonNull(onBackToLobby);
        this.onLeave = Objects.requireNonNull(onLeave);
        AppFonts.apply(this);
        getStyleClass().add("p2p-game");
        getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/p2p-game.css")).toExternalForm());
        getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/com/team10/tetris/multi-game.css")).toExternalForm());

        List<Node> nodes = new ArrayList<>();
        nameLabel = at(display(new Label("나 · " + match.nameOf(match.myId())), "p2p-name"), 120, 24);
        nodes.add(nameLabel);
        myScore.getStyleClass().add("p2p-score");
        nodes.add(at(myScore, 120, 52));
        myFrame = frame(120, 80, 260, 500);
        nodes.add(myFrame);
        nodes.add(at(myBoard, 130, 90));
        nodes.add(myOverflow);
        myOut.getStyleClass().add("multi-out-big");
        myOut.setStyle(DISPLAY_FONT);
        myOut.setPrefWidth(240);
        myOut.setWrapText(true);
        myOut.setAlignment(Pos.CENTER);
        myOut.setVisible(false);
        nodes.add(at(myOut, 130, 280));
        nextPanel = sidePanel("NEXT", next, 10, 80);
        holdPanel = sidePanel("HOLD", hold, 10, 240);
        nodes.add(nextPanel);
        nodes.add(holdPanel);
        attackPreview.setId("multi-attack-preview");
        attackPreview.getStylesheets().add(
                BattleDesign.class.getResource("/com/team10/tetris/battle-design.css").toExternalForm());
        size(attackPreview, 108, 138);
        attackPreview.fit(108, 138);
        centerPanel = centerPanel();
        nodes.addAll(List.of(at(attackPreview, 10, 400), centerPanel));
        latencyChip.getStyleClass().add("p2p-latency");
        size(latencyChip, 100, 30);
        latencyChip.setAlignment(Pos.CENTER);
        nodes.add(at(latencyChip, 420, 296));
        incoming.getStyleClass().add("multi-incoming");
        incoming.setPrefWidth(200);
        incoming.setWrapText(true);
        nodes.add(at(incoming, 420, 340));
        lagBox.getStyleClass().add("p2p-lag-box");
        size(lagBox, 200, 60);
        lagWarning.getStyleClass().add("p2p-lag-text");
        nodes.add(at(lagBox, 420, 420));
        nodes.add(at(lagWarning, 432, 428));

        List<PlayerInfo> others = match.opponents();
        for (int i = 0; i < others.size() && i < OPPONENT_X.length; i++) {
            nodes.addAll(opponentNodes(others.get(i), OPPONENT_X[i]));
        }
        logPanel = logPanel();
        nodes.add(logPanel);
        Label controls = controlsLabel = new Label(controlsText());
        controls.getStyleClass().add("p2p-controls");
        Label note = noteLabel = new Label("공격 줄은 받을 줄이 가장 적은 상대에게 자동으로 갑니다.");
        note.getStyleClass().add("p2p-note");
        if (chat == null) {
            nodes.add(at(controls, 640, 530));
            nodes.add(at(note, 640, 556));
        } else {
            // 오른쪽 아래를 채팅이 쓰므로 조작 안내와 공격 규칙 안내는 가운데 아래 빈 칸으로 옮긴다.
            controls.setWrapText(true);
            controls.setPrefWidth(206);
            note.setWrapText(true);
            note.setPrefWidth(206);
            nodes.add(at(controls, 418, 494));
            nodes.add(at(note, 418, 580));
            nodes.add(at(chat, 640, 512));
        }

        Region sky = new Region();
        sky.getStyleClass().add("p2p-sky");
        sky.setEffect(new GaussianBlur(4));
        sky.setCache(true);
        Region wall = new Region();
        wall.getStyleClass().add("p2p-wall");
        wall.setEffect(new GaussianBlur(4));
        wall.setCache(true);
        for (Label label : new Label[] {portraitScoreCap, portraitLinesCap}) label.getStyleClass().add("multi-portrait-cap");
        portraitScore.getStyleClass().add("multi-portrait-score");
        portraitLines.getStyleClass().add("multi-portrait-lines");
        portraitMode.getStyleClass().add("multi-portrait-dim");
        portraitClock.getStyleClass().add("multi-portrait-dim");
        portraitAlive.getStyleClass().add("p2p-chip");
        size(portraitAlive, 100, 28);
        portraitAlive.setAlignment(Pos.CENTER);
        for (Label label : new Label[] {portraitScore, portraitLines}) {
            label.setStyle("-fx-font-family: '" + AppFonts.NUMERIC_FAMILY + "';");
        }
        for (Label label : new Label[] {portraitScoreCap, portraitScore, portraitLinesCap, portraitLines, portraitMode,
                portraitClock, portraitAlive}) {
            label.setVisible(false);
            label.setMouseTransparent(true);
            nodes.add(label);
        }
        Region dim = new Region();
        dim.getStyleClass().add("p2p-dim");
        overlayDim.getStyleClass().add("p2p-overlay-dim");
        overlayDim.setVisible(false);
        overlay.setPickOnBounds(false);
        overlay.setPrefSize(DesignStage.WIDTH, DesignStage.HEIGHT);
        DesignStage stage = designStage = new DesignStage();
        stage.fullBleed(sky);
        stage.fullBleed(wall);
        stage.fullBleed(dim);
        stage.layer(nodes.toArray(new Node[0]));
        character.setVolumeSupplier(() -> effectVolume.getAsInt());
        character.layoutFor(false);
        stage.clippedLayer(attackFx, clearBanner).setMouseTransparent(true);
        stage.clippedLayer(character).setMouseTransparent(true);
        stage.fullBleed(overlayDim);
        // 맨 위 층이 빈 곳에서 마우스를 가로채면 아래 채팅 버튼(끄기·이모티콘·보내기)을 누를 수 없다.
        stage.layer(overlay).setPickOnBounds(false);
        stage.layer(menuLayer).setPickOnBounds(false);
        setCenter(stage);
        // 창이 세로(너비 < 높이)로 바뀌면 Final v2 세로 시안(I-P23~27, 640×900) 배치로 다시 놓는다.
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
                leaving = true;
                if (finishClip != null && finishClip.playing()) finishClip.skip();
            } else {
                leaving = false;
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

    // ---- 가로(960×640)와 세로(Final v2 I-P23, 640×900) 배치 ----

    /** 위쪽 왼쪽 모서리가 (x, y)에 오도록 배율을 주고 옮긴다(배율은 가운데 기준이라 보정). */
    private static void spot(Node node, double x, double y, double scale, double width, double height) {
        node.setScaleX(scale);
        node.setScaleY(scale);
        node.setLayoutX(x - width * (1 - scale) / 2);
        node.setLayoutY(y - height * (1 - scale) / 2);
    }

    private List<Node> movable() {
        List<Node> list = new ArrayList<>(List.of(nameLabel, myScore, myFrame, myBoard, myOut, nextPanel, holdPanel,
                attackPreview, centerPanel, latencyChip, incoming, lagBox, lagWarning, logPanel, controlsLabel, noteLabel));
        for (Opponent o : opponents) list.addAll(List.of(o.name(), o.frame(), o.board(), o.score(), o.pending(), o.out(), o.attacked()));
        if (chat != null) list.add(chat);
        return list;
    }

    private void applyOrientation() {
        boolean wantPortrait = getWidth() > 0 && getWidth() < getHeight();
        if (orientationApplied && wantPortrait == portrait) return;
        if (landscapeSpots.isEmpty()) {
            for (Node node : movable()) landscapeSpots.put(node, new double[] {node.getLayoutX(), node.getLayoutY()});
        }
        orientationApplied = true;
        portrait = wantPortrait;
        character.layoutFor(portrait);
        double width = portrait ? 640 : 960, height = portrait ? 900 : 640;
        designStage.setDesignSize(width, height);
        overlay.setPrefSize(width, height);
        if (menu != null) BattleDesign.place(menu, 0, 0, width, height);
        // 먼저 가로 배치로 돌려 놓고, 세로이면 시안 자리로 옮긴다.
        landscapeSpots.forEach((node, spot) -> {
            node.setScaleX(1);
            node.setScaleY(1);
            node.relocate(spot[0], spot[1]);
        });
        size(myFrame, 260, 500);
        myOut.setPrefWidth(240);
        incoming.setPrefWidth(200);
        incoming.setWrapText(true);
        size(lagBox, 200, 60);
        lagWarning.setWrapText(false);
        lagWarning.setPrefWidth(Region.USE_COMPUTED_SIZE);
        controlsLabel.setWrapText(chat != null);
        controlsLabel.setPrefWidth(chat == null ? Region.USE_COMPUTED_SIZE : 206);
        noteLabel.setWrapText(chat != null);
        noteLabel.setPrefWidth(chat == null ? Region.USE_COMPUTED_SIZE : 206);
        for (Opponent o : opponents) {
            o.name().setPrefWidth(100);
            o.out().setPrefWidth(92);
            o.attacked().setPrefWidth(92);
        }
        centerPanel.setVisible(true);
        myScore.setVisible(true);
        for (Label label : new Label[] {portraitScoreCap, portraitScore, portraitLinesCap, portraitLines, portraitMode,
                portraitClock, portraitAlive}) label.setVisible(false);
        if (portrait) layoutPortrait();
        positionOverlay();
        redraw();
    }

    private void layoutPortrait() {
        at(nameLabel, 20, 14);
        centerPanel.setVisible(false);
        myScore.setVisible(false);
        at(portraitScoreCap, 20, 46);
        at(portraitScore, 20, 60);
        at(portraitLinesCap, 250, 46);
        at(portraitLines, 250, 60);
        at(portraitMode, 360, 50);
        at(portraitClock, 360, 70);
        at(portraitAlive, 520, 18);
        for (Label label : new Label[] {portraitScoreCap, portraitScore, portraitLinesCap, portraitLines, portraitMode,
                portraitClock, portraitAlive}) label.setVisible(true);
        portraitMode.setText(match.config().rule().label() + " · " + match.config().difficulty().toString().toUpperCase()
                + " · " + match.players().size() + "인");
        // 내 보드: 300×580 틀 안에 288×568 칸
        size(myFrame, 300, 580);
        at(myFrame, 20, 150);
        spot(myBoard, 28, 156, 568.0 / 480, 240, 480);
        at(myOut, 50, 400);
        at(nextPanel, 356, 150);
        at(holdPanel, 470, 150);
        at(attackPreview, 20, 744);
        at(latencyChip, 356, 314);
        size(lagBox, 150, 44);
        at(lagBox, 466, 304);
        lagWarning.setWrapText(true);
        lagWarning.setPrefWidth(138);
        at(lagWarning, 472, 308);
        incoming.setWrapText(false);
        incoming.setPrefWidth(280);
        at(incoming, 250, 104);
        // 상대 보드: 오른쪽 열에 최대 3개를 90 간격으로 (배율 0.9)
        for (int i = 0; i < opponents.size(); i++) {
            Opponent o = opponents.get(i);
            double x = 356 + 90 * i;
            o.name().setPrefWidth(88);
            at(o.name(), x, 350);
            spot(o.frame(), x, 372, 0.9, 100, 196);
            spot(o.board(), x + 3.6, 375.6, 0.9, 92, 184);
            at(o.score(), x, 552);
            at(o.pending(), x, 572);
            o.out().setPrefWidth(82);
            at(o.out(), x + 3, 430);
            o.attacked().setPrefWidth(82);
            at(o.attacked(), x + 3, 378);
        }
        spot(logPanel, 356, 606, 0.87, 304, 150);
        controlsLabel.setWrapText(true);
        controlsLabel.setPrefWidth(168);
        at(controlsLabel, 140, 744);
        noteLabel.setWrapText(true);
        noteLabel.setPrefWidth(168);
        at(noteLabel, 140, 830);
        if (chat != null) at(chat, 316, 744);
    }

    /** 결과·끊김 창을 시안 자리(가운데)에 놓는다. */
    private void positionOverlay() {
        if (overlayPanel == null) return;
        double width = portrait ? 640 : 960, height = portrait ? 900 : 640;
        double panelWidth = overlayPanel.getPrefWidth(), panelHeight = overlayPanel.getPrefHeight();
        at(overlayPanel, (width - panelWidth) / 2,
                overlayIsDisconnect ? (portrait ? 300 : 180) : Math.max(20, (height - panelHeight) / 2));
    }

    // ---- 화면 조각 ----

    private Pane centerPanel() {
        Pane panel = panel(200, 200);
        Label chip = new Label("● " + match.config().rule().label() + " · " + match.players().size() + "인");
        chip.getStyleClass().add("p2p-chip");
        size(chip, 150, 26);
        chip.setAlignment(Pos.CENTER);
        at(chip, 25, 14);
        clockCaption.getStyleClass().add("p2p-caption");
        center(clockCaption, 58);
        clock.getStyleClass().add("p2p-clock");
        clock.setStyle(DISPLAY_FONT);
        center(clock, 78);
        Label level = new Label(match.config().difficulty().toString().toUpperCase() + " · 모두 동일");
        level.getStyleClass().add("p2p-level");
        center(level, 146);
        panel.getChildren().addAll(chip, clockCaption, clock, level);
        return at(panel, 420, 80);
    }

    private List<Node> opponentNodes(PlayerInfo player, double x) {
        Label name = new Label(player.name());
        name.getStyleClass().add("multi-opponent-name");
        name.setStyle(DISPLAY_FONT);
        name.setPrefWidth(100);
        at(name, x, 80);
        Region frame = frame(x, 106, 100, 196);
        Canvas board = new Canvas(92, 184);
        at(board, x + 4, 110);
        Label score = new Label();
        score.getStyleClass().add("p2p-score");
        at(score, x, 308);
        Label pending = new Label();
        pending.getStyleClass().add("p2p-note");
        at(pending, x, 326);
        Label out = new Label();
        out.getStyleClass().add("multi-out-small");
        out.setStyle(DISPLAY_FONT);
        out.setPrefWidth(92);
        out.setAlignment(Pos.CENTER);
        out.setWrapText(true);
        out.setVisible(false);
        at(out, x + 4, 180);
        Label attacked = new Label();
        attacked.getStyleClass().add("multi-attacked");
        attacked.setPrefWidth(92);
        attacked.setAlignment(Pos.CENTER);
        attacked.setVisible(false);
        at(attacked, x + 4, 112);
        Canvas overflow = CanvasBoardRenderer.overflowAbove(board);
        opponents.add(new Opponent(player.id(), name, board, overflow, frame, score, pending, out, attacked));
        return List.of(name, frame, board, overflow, score, pending, out, attacked);
    }

    private Pane logPanel() {
        Pane panel = panel(304, 150);
        Label title = at(new Label("공격 기록"), 14, 12);
        title.getStyleClass().add("p2p-caption-small");
        panel.getChildren().add(title);
        for (int i = 0; i < LOG_LINES; i++) {
            Label line = at(new Label(), 14, 38 + 26 * i);
            line.getStyleClass().add("multi-log");
            logLines.add(line);
            panel.getChildren().add(line);
        }
        return at(panel, 640, 360);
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
                + KeyText.of(keys.keyFor(GameCommand.HOLD)) + " 보관";
    }

    // ---- 입력과 진행 ----

    private void leave(boolean toLobby) {
        if (!match.finished()) return;
        timer.stop();
        if (toLobby && !match.disconnected()) onBackToLobby.run();
        else onLeave.run();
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
        int emoji = ChatPanel.emojiIndexOf(code);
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

    private java.util.function.BooleanSupplier demoMode = () -> false;

    public void setDemoMode(java.util.function.BooleanSupplier enabled) { demoMode = Objects.requireNonNull(enabled); }

    void setSettingsWindow(GameSettings settings, java.util.function.Consumer<DisplayMode> onDisplayModeChanged) {
        this.settings = Objects.requireNonNull(settings);
        this.onDisplayModeChanged = Objects.requireNonNull(onDisplayModeChanged);
    }

    private void openMenu() {
        held.clear();
        repeatAfterMs.clear();
        menu = new P2pSettingsPane(settings, onDisplayModeChanged, this::closeMenu, () -> {
            closeMenu();
            match.forfeit();
        }, "기권하면 현재 경기에서 탈락하고 남은 참가자의 경기를 관전합니다.");
        BattleDesign.place(menu, 0, 0, portrait ? 640 : 960, portrait ? 900 : 640);
        menuLayer.getChildren().setAll(menu);
        menu.requestFocus();
    }

    private void closeMenu() {
        menu.discardChanges();
        menuLayer.getChildren().clear();
        menu = null;
        keys = settings.getKeyBindings();
        controlsLabel.setText(controlsText());
        renderer.setPalette(BlockPalette.of(settings.isColorBlindMode()));
        requestFocus();
    }

    private void onKeyPressed(KeyEvent event) {
        if (menu != null) return;
        if (finishClip != null && finishClip.playing()) {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.ESCAPE || event.getCode() == KeyCode.SPACE) {
                finishClip.skip();
            }
            event.consume();
            return;
        }
        if (chat != null && !match.finished() && handleChatKey(event)) return;
        if (match.finished()) {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                leave(true);
                event.consume();
            }
            return;
        }
        if (settings != null && event.getCode() == KeyCode.ESCAPE && !match.iAmOut()) {
            openMenu();
            event.consume();
            return;
        }
        match.configureDemo(demoMode.getAsBoolean());
        int demo = GameKeyInput.demoShortcut(event.getCode(), event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown());
        if (demo != 0 && match.requestDemo(demo)) { redraw(); event.consume(); return; }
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

    private Optional<GameCommand> commandFor(KeyEvent event) {
        boolean modifier = event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown();
        return GameKeyInput.resolve(event.getCode(), modifier, keys, false)
                .filter(GameKeyInput.Action.Command.class::isInstance)
                .map(action -> ((GameKeyInput.Action.Command) action).command());
    }

    /** 한 프레임: 경과 시간 진행과 누르고 있는 키 반복. */
    void advanceFrame(int elapsedMs) {
        character.advance(elapsedMs);
        shake.advance(elapsedMs);
        glow.advance(elapsedMs);
        match.advance(elapsedMs);
        if (!match.finished()) {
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

    // ---- 그리기 ----

    /** 현재 상태로 다시 그린다. */
    public void redraw() {
        GameSnapshot mine = match.mySnapshot();
        if (!match.iAmOut() && !match.finished()) character.observeCleared(mine.totalClearedLines());
        else character.dismiss();
        drawBoardFeedback(mine);
        renderer.drawBoard(myBoard, mine);
        renderer.drawOverflow(myOverflow, mine);
        renderer.drawNext(next, mine);
        renderer.drawHold(hold, mine);
        myScore.setText(scoreText(mine));
        portraitScore.setText(String.format("%06d", mine.score()));
        portraitLines.setText(String.valueOf(mine.totalClearedLines()));
        attackPreview.draw(renderer, mine.pendingAttack());
        Optional<Integer> myPlace = match.place(match.myId());
        boolean out = match.iAmOut();
        myOut.setVisible(out && !match.finished());
        myOut.setText(myPlace.map(place -> "탈락 · " + place + "위\n다른 사람의 경기를 보는 중").orElse("탈락\n결과를 기다리는 중"));
        List<AttackEvent> attacks = match.recentAttacks();
        drawAttackFeedback(attacks);
        drawOpponents(attacks);
        drawIncoming(attacks);
        drawLog(attacks);
        drawClock();
        drawLatency();
        int alive = (int) match.players().stream().filter(player -> match.place(player.id()).isEmpty()).count();
        portraitAlive.setText("생존 " + alive + " / " + match.players().size());
        if (match.finished() && !overlayShown) {
            overlayShown = true;
            if (menu != null) closeMenu();
            if (match.disconnected()) showDisconnected();
            else {
                List<Standing> standings = match.standings().orElseThrow();
                if (finishClip == null) showStandings(standings);
                else finishClip.play(() -> {
                    if (!leaving) showStandings(standings);
                });
            }
        }
    }

    public void setCharacterSkin(com.team10.tetris.shop.Skin skin) { character.useImage(skin.characterImage()); }

    private void drawBoardFeedback(GameSnapshot snapshot) {
        int landed = match.myLandingCount();
        int cleared = snapshot.totalClearedLines();
        if (seenLandings >= 0 && landed != seenLandings) {
            int rows = snapshot.clearingRows().size();
            if (rows >= 4) shake.start(ScreenShake.TETRIS_PX, ScreenShake.TETRIS_MS);
            else if (rows > 0) shake.start(ScreenShake.CLEAR_PX, ScreenShake.CLEAR_MS);
            else shake.start(ScreenShake.LAND_PX, ScreenShake.LAND_MS);
        }
        if (seenCleared >= 0 && cleared > seenCleared) {
            if (cleared - seenCleared >= 4) glow.startTetris();
            else glow.start();
        }
        seenLandings = landed;
        seenCleared = cleared;
        landingSound.observe(landed);
        myBoard.setTranslateY(screenShake.getAsBoolean() ? shake.offsetY() : 0);
        myBoard.setEffect(glow.active() ? new Glow(glow.level()) : null);
        Rectangle2D board = boardBounds(myBoard);
        clearBanner.relocate(board.getMinX(), board.getMinY() + 100);
        clearBanner.update(match.myClearBannerSeq(), match.myClearBanner());
    }

    private void drawAttackFeedback(List<AttackEvent> attacks) {
        for (AttackEvent event : attacks) {
            if (event.sequence() <= seenAttack) continue;
            seenAttack = event.sequence();
            if (match.finished()) continue;
            boolean outgoing = event.fromId() == match.myId();
            if (!outgoing && event.toId() != match.myId()) continue;
            int otherId = outgoing ? event.toId() : event.fromId();
            opponents.stream().filter(other -> other.id() == otherId).findFirst().ifPresent(other -> {
                Rectangle2D mine = boardBounds(myBoard), theirs = boardBounds(other.board());
                attackFx.fire(outgoing ? mine : theirs, outgoing ? theirs : mine, event.lineCount());
                AttackSound.play(attackVolume.getAsInt(), event.lineCount(), outgoing);
            });
        }
    }

    private static Rectangle2D boardBounds(Canvas board) {
        var bounds = board.getBoundsInParent();
        return new Rectangle2D(bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
    }

    private void drawOpponents(List<AttackEvent> attacks) {
        for (Opponent opponent : opponents) {
            Optional<GameSnapshot> snapshot = match.board(opponent.id());
            if (snapshot.isPresent()) {
                renderer.drawBoard(opponent.board(), snapshot.get());
                renderer.drawOverflow(opponent.overflow(), snapshot.get());
                opponent.score().setText(String.format("%06d", snapshot.get().score()));
                int pending = snapshot.get().pendingAttack().size();
                opponent.pending().setText(portrait ? (pending == 0 ? "공격 없음" : "공격 " + pending + "줄")
                        : pending == 0 ? "대기 공격 없음" : "대기 공격 " + pending + "줄");
            } else {
                GraphicsContext g = opponent.board().getGraphicsContext2D();
                g.setFill(Color.web("#120C0A"));
                g.fillRect(0, 0, opponent.board().getWidth(), opponent.board().getHeight());
                opponent.score().setText("------");
                opponent.pending().setText(portrait ? "대기 중" : "보드를 기다리는 중");
            }
            Optional<Integer> place = match.place(opponent.id());
            opponent.out().setVisible(place.isPresent());
            place.ifPresent(value -> opponent.out().setText(match.leftGame(opponent.id()) ? "나감" : "탈락\n" + value + "위"));
            int toThem = attacks.stream().filter(event -> event.fromId() == match.myId() && event.toId() == opponent.id())
                    .mapToInt(AttackEvent::lineCount).sum();
            opponent.attacked().setVisible(toThem > 0);
            opponent.attacked().setText("▶ 공격 +" + toThem);
            opponent.frame().getStyleClass().remove("multi-target");
            if (toThem > 0) opponent.frame().getStyleClass().add("multi-target");
        }
    }

    private void drawIncoming(List<AttackEvent> attacks) {
        List<String> parts = attacks.stream().filter(event -> event.toId() == match.myId())
                .map(event -> match.nameOf(event.fromId()) + " +" + event.lineCount() + "줄").toList();
        incoming.setVisible(!parts.isEmpty());
        incoming.setText(parts.isEmpty() ? "" : "받은 공격\n" + String.join(" · ", parts));
    }

    private void drawLog(List<AttackEvent> attacks) {
        int from = Math.max(0, attacks.size() - LOG_LINES);
        List<AttackEvent> shown = attacks.subList(from, attacks.size());
        for (int i = 0; i < LOG_LINES; i++) {
            Label line = logLines.get(i);
            if (i < shown.size()) {
                AttackEvent event = shown.get(shown.size() - 1 - i);
                line.setText(nameFor(event.fromId()) + " → " + nameFor(event.toId()) + "  " + event.lineCount() + "줄");
            } else {
                line.setText(i == 0 && attacks.isEmpty() ? "아직 공격이 없습니다." : "");
            }
        }
    }

    private String nameFor(int id) {
        return id == match.myId() ? "나" : match.nameOf(id);
    }

    private static String scoreText(GameSnapshot snapshot) {
        return "점수 " + String.format("%06d", snapshot.score()) + "  ·  삭제 " + snapshot.totalClearedLines() + "줄";
    }

    private void drawClock() {
        long remaining = match.remainingTimeMs();
        if (remaining < 0) {
            clockCaption.setText(match.iAmOut() ? "결과를 기다리는 중" : "시간 제한 없음");
            clock.setText("--:--");
        } else if (remaining == 0 && !match.finished()) {
            clockCaption.setText("결과 확인 중…");
            clock.setText("00:00");
        } else {
            long seconds = (remaining + 999) / 1000;
            clockCaption.setText("남은 시간");
            clock.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
        }
        portraitClock.setText(clock.getText().equals("--:--") ? clockCaption.getText() : clockCaption.getText() + "  " + clock.getText());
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

    /** 내 순위 제목: "1위!" / "3위". */
    static String placeTitle(List<Standing> standings, int myId) {
        int place = standings.stream().filter(standing -> standing.playerId() == myId)
                .mapToInt(Standing::place).findFirst().orElse(standings.size());
        return place == 1 ? "1위!" : place + "위";
    }

    private void showStandings(List<Standing> standings) {
        overlayDim.setVisible(true);
        overlayButtons.clear();
        double height = 236 + 64 * standings.size();
        Pane panel = panel(520, height);
        Label title = new Label(placeTitle(standings, match.myId()));
        boolean first = title.getText().equals("1위!");
        title.getStyleClass().addAll("p2p-result-title", first ? "p2p-result-win" : "p2p-result-other");
        title.setStyle(DISPLAY_FONT);
        title.setPrefWidth(516);
        title.setAlignment(Pos.CENTER);
        at(title, 0, 36);
        panel.getChildren().add(title);
        for (int i = 0; i < standings.size(); i++) {
            Standing standing = standings.get(i);
            boolean mine = standing.playerId() == match.myId();
            Pane row = new Pane();
            row.getStyleClass().addAll("p2p-result-row", mine ? "p2p-row-win" : "p2p-row-other");
            size(row, 460, 54);
            at(row, 30, 130 + 64 * i);
            Label place = new Label(standing.place() + "위");
            place.getStyleClass().add("p2p-result-name");
            place.setStyle(DISPLAY_FONT);
            at(place, 16, 14);
            Label name = new Label(standing.name() + (mine ? " (나)" : ""));
            name.getStyleClass().add("p2p-result-name");
            name.setStyle(DISPLAY_FONT);
            at(name, 80, 14);
            Label score = new Label("점수 " + String.format("%06d", standing.score()));
            score.getStyleClass().add("p2p-result-detail");
            at(score, 320, 18);
            row.getChildren().addAll(place, name, score);
            panel.getChildren().add(row);
        }
        double buttonY = height - 80;
        Button lobby = button("▶ 대기실로", 220, 48, () -> leave(true));
        lobby.getStyleClass().add("p2p-primary");
        at(lobby, 30, buttonY);
        Button exit = button("방에서 나가기", 220, 48, () -> leave(false));
        at(exit, 270, buttonY);
        panel.getChildren().addAll(lobby, exit);
        overlayPanel = panel;
        overlayIsDisconnect = false;
        positionOverlay();
        overlayButtons.add(lobby);
        overlayButtons.add(exit);
        overlay.getChildren().setAll(panel);
        lobby.requestFocus();
    }

    private void showDisconnected() {
        overlayDim.setVisible(true);
        overlayButtons.clear();
        Pane panel = panel(460, 280);
        Label title = new Label("연결 끊김");
        title.getStyleClass().add("p2p-disconnect-title");
        title.setStyle(DISPLAY_FONT);
        title.setPrefWidth(456);
        title.setAlignment(Pos.CENTER);
        at(title, 0, 34);
        Label line = new Label("방과의 연결이 끊겼습니다.");
        line.getStyleClass().add("p2p-disconnect-line");
        line.setPrefWidth(456);
        line.setAlignment(Pos.CENTER);
        at(line, 0, 104);
        Label sub = new Label("방장이 방을 닫았거나 네트워크가 끊겼습니다.");
        sub.getStyleClass().add("p2p-note");
        sub.setPrefWidth(456);
        sub.setAlignment(Pos.CENTER);
        at(sub, 0, 134);
        Button leave = button("▶ 처음 화면으로", 380, 52, () -> leave(false));
        leave.getStyleClass().add("p2p-primary");
        at(leave, 38, 190);
        panel.getChildren().addAll(title, line, sub, leave);
        overlayPanel = panel;
        overlayIsDisconnect = true;
        positionOverlay();
        overlayButtons.add(leave);
        overlay.getChildren().setAll(panel);
        leave.requestFocus();
    }

    private Button button(String text, double width, double height, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().addAll("p2p-button", "p2p-medium");
        button.setStyle(DISPLAY_FONT);
        size(button, width, height);
        button.setOnAction(event -> action.run());
        return button;
    }

    /** 결과 창의 버튼(테스트용). */
    List<Button> overlayButtons() {
        return List.copyOf(overlayButtons);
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
