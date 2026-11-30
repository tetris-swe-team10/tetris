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
import com.team10.tetris.game.versus.VersusRule;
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
import com.team10.tetris.ui.CanvasBoardRenderer;
import com.team10.tetris.ui.DesignStage;
import com.team10.tetris.ui.FinishClip;
import com.team10.tetris.ui.MediaFinishClip;
import com.team10.tetris.ui.BattleDesign;

import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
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
    private final Canvas[] overflows = {CanvasBoardRenderer.overflowAbove(boards[0]), CanvasBoardRenderer.overflowAbove(boards[1])};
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
    private final BattleDesign.Preview preview = new BattleDesign.Preview();
    private final BattleDesign.Queue queue = new BattleDesign.Queue();
    private final BattleDesign.ItemCard item = new BattleDesign.ItemCard();
    private final Region[] frames = {new Region(), new Region()};
    private final Label[] scores = {BattleDesign.label("", "battle-score"), BattleDesign.label("", "battle-score")};
    private final Label[] lines = {BattleDesign.label("", "battle-detail"), BattleDesign.label("", "battle-detail")};
    private final Button settingsButton = new Button("설정");
    private final Button chatButton = new Button("채팅");
    private BattleDesign battleDesign;
    private BattleDesign.Layout layout;
    private final Label waitingOpponent = new Label();
    private final Label peerQueue = BattleDesign.label("", "battle-detail");
    private final Label clockCaption = new Label(), clock = new Label();
    private final Label latencyChip = new Label();
    private final Label lagWarning = new Label("연결이 느립니다.\n네트워크 상태를 확인하세요.");
    private final Region lagBox = new Region();
    private final Region overlayDim = new Region();
    private final Pane overlay = new Pane();
    private final Pane menuLayer = new Pane();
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
    private Pane overlayPanel;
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
        this.chat = chatSession == null ? null : com.team10.tetris.chat.ChatPanel.compact(chatSession, this::returnFromChat);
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

        myNameLabel = BattleDesign.label(playerName(true), "battle-caption");
        peerNameLabel = BattleDesign.label(playerName(false), "battle-caption");
        for (Label score : scores) score.setStyle(DISPLAY_FONT);
        waitingOpponent.getStyleClass().add("p2p-waiting");
        waitingOpponent.setAlignment(Pos.CENTER);
        waitingOpponent.setWrapText(true);
        waitingOpponent.setMouseTransparent(true);
        clockCaption.getStyleClass().add("battle-caption");
        clock.getStyleClass().add("battle-score");
        clock.setStyle(DISPLAY_FONT);
        latencyChip.getStyleClass().add("p2p-latency");
        latencyChip.setAlignment(Pos.CENTER);
        lagBox.getStyleClass().add("p2p-lag-box");
        lagWarning.getStyleClass().add("p2p-lag-text");
        settingsButton.getStyleClass().add("p2p-button");
        settingsButton.setId("battle-p2p-settings");
        settingsButton.setFocusTraversable(false);
        settingsButton.setVisible(settings != null);
        settingsButton.setOnAction(event -> openMenu());
        List<Node> nodes = new ArrayList<>(List.of(frames[0], boards[0], overflows[0], frames[1], boards[1], overflows[1],
                myNameLabel, peerNameLabel, scores[0], scores[1], lines[0], lines[1], clearBanner,
                waitingOpponent, peerQueue, preview, queue, item, clockCaption, clock, latencyChip, lagBox, lagWarning,
                settingsButton, attackFx));
        BattleDesign.mouseControls(boards[0], command -> {
            if (menu == null && match.result().isEmpty()) {
                match.handle(command);
                requestFocus();
                redraw();
            }
        });
        if (chat != null) {
            chat.hideKeyHints();
            chatButton.getStyleClass().add("p2p-button");
            chatButton.setId("battle-p2p-chat");
            chatButton.setOnAction(event -> {
                if (chat.isVisible()) chat.close();
                else openChat();
            });
            nodes.addAll(List.of(chat, chatButton));
        }
        seenSentAttack = match.sentAttackSeq();
        seenReceivedAttack = match.receivedAttackSeq();

        overlayDim.getStyleClass().add("p2p-overlay-dim");
        overlayDim.setVisible(false);
        overlay.setPickOnBounds(false);
        menuLayer.setPickOnBounds(false);
        DesignStage stage = new DesignStage();
        designStage = stage;
        battleDesign = new BattleDesign(stage);
        stage.layer(nodes.toArray(Node[]::new)).setPickOnBounds(false);
        character.setVolumeSupplier(() -> effectVolume.getAsInt());
        if (settings != null) setCharacterSkin(com.team10.tetris.shop.SkinCatalog.of(settings.getProfile()));
        stage.clippedLayer(character).setMouseTransparent(true);
        stage.fullBleed(overlayDim);
        stage.layer(overlay).setPickOnBounds(false);
        stage.layer(menuLayer).setPickOnBounds(false);
        setFinishClip(MediaFinishClip.loadIfPresent());
        setCenter(stage);
        // 결과·끊김 창이 떠 있는 동안 창이 세로면 Final v2 I-P19(640×900)처럼 세로 시안 자리에 놓는다.
        javafx.beans.value.ChangeListener<Number> reshape = (observable, before, after) -> updateLayout();
        widthProperty().addListener(reshape);
        heightProperty().addListener(reshape);
        updateLayout();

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

    /** 승패가 정해진 순간 한 번만 결과를 전달한다(도전과제 기록용). */
    public void setOnOutcome(java.util.function.Consumer<P2pMatch.Outcome> onOutcome) {
        this.onOutcome = Objects.requireNonNull(onOutcome);
    }

    /** 결과가 정해질 때 내 최종 점수를 한 번 전달한다(상점 점수 적립용). 승패와 상관없이 낸다. */
    public void setOnFinalScore(java.util.function.IntConsumer onFinalScore) {
        this.onFinalScore = Objects.requireNonNull(onFinalScore);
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
            if (!overlayButtons.isEmpty() && BattleDesign.navigate(overlayButtons, event.getCode(), getScene())) {
                event.consume();
            }
            return;
        }
        if (settings != null && event.getCode() == KeyCode.ESCAPE) { // 설정이 있을 때만 ESC 설정 창(#201)
            openMenu();
            event.consume();
            return;
        }
        if (settings != null) {
            match.configureDemo(settings.isDemoMode());
            int demo = GameKeyInput.demoShortcut(event.getCode(), event.isAltDown() || event.isControlDown() || event.isMetaDown() || event.isShiftDown());
            if (demo != 0 && match.requestDemo(demo)) { redraw(); event.consume(); return; }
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
        if (code == KeyCode.ENTER && getScene() != null
                && getScene().getFocusOwner() instanceof javafx.scene.control.ButtonBase focused) {
            for (Node node = focused; node != null; node = node.getParent()) {
                if (node == chat) {
                    focused.fire();
                    event.consume();
                    return true;
                }
            }
        }
        if (code == KeyCode.ESCAPE && chat.isOpen()) {
            chat.close();
            event.consume();
            return true;
        }
        if (chat.isTyping()) return true; // 입력칸이 보내기와 문자 입력을 처리한다.
        int emoji = com.team10.tetris.chat.ChatPanel.emojiIndexOf(code);
        if (emoji >= 0) {
            chat.sendEmoji(emoji);
            event.consume();
            return true;
        }
        if (code == KeyCode.ENTER) {
            openChat();
            event.consume();
            return true;
        }
        return false;
    }

    private void openChat() {
        held.clear();
        repeatAfterMs.clear();
        chat.setVisible(true);
        chat.open();
    }

    private void returnFromChat() {
        if (layout.portrait()) chat.setVisible(false);
        requestFocus();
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
        if (settings == null || menu != null || match.result().isPresent()) return;
        held.clear();
        repeatAfterMs.clear();
        menu = new P2pSettingsPane(settings, mode -> {
            onDisplayModeChanged.accept(mode);
            updateLayout();
        }, this::closeMenu, this::forfeit);
        BattleDesign.place(menu, 0, 0, layout.width, layout.height);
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
        updateLayout();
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

    /** 1인 게임과 같은 연출: 내려앉으면 약하게, 줄을 지우면 크게(4줄은 더 크게) 흔들고, 줄이 사라지면 빛낸다. */
    private void detectMyEffects(GameSnapshot mine) {
        int landings = match.myLandingCount(), cleared = match.myTotalClearedLines();
        if (seenLandings >= 0 && landings != seenLandings) {
            if (mine.clearingRows().isEmpty())
                shake.start(com.team10.tetris.ui.ScreenShake.LAND_PX, com.team10.tetris.ui.ScreenShake.LAND_MS);
            else if (mine.clearingRows().size() >= 4)
                shake.start(com.team10.tetris.ui.ScreenShake.TETRIS_PX, com.team10.tetris.ui.ScreenShake.TETRIS_MS);
            else shake.start(com.team10.tetris.ui.ScreenShake.CLEAR_PX, com.team10.tetris.ui.ScreenShake.CLEAR_MS);
        }
        if (seenCleared >= 0 && cleared > seenCleared) {
            if (cleared - seenCleared >= 4) glow.startTetris(); else glow.start();
        }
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
    public void setCharacterSkin(com.team10.tetris.shop.Skin skin) {
        character.useImage(skin.characterImage());
    }

    public void setEffectVolume(java.util.function.IntSupplier effectVolume) {
        this.effectVolume = Objects.requireNonNull(effectVolume);
    }

    /** 공격음 음량(0~100)을 알려 주는 곳. 설정과 연결한다. 기본은 100. */
    public void setAttackVolume(java.util.function.IntSupplier attackVolume) {
        this.attackVolume = Objects.requireNonNull(attackVolume);
    }

    /** 내가 보냈거나 받은 공격이 새로 생겼으면 연출과 효과음을 한 번 낸다. 같은 공격은 다시 내지 않는다. */
    private void showNewAttacks() {
        // 보드 캔버스가 놓인 자리를 그대로 쓴다(연출 층과 같은 시안 좌표). 레이아웃이 바뀌어도 빛줄기가 보드를 따라간다.
        javafx.geometry.Rectangle2D mine = new javafx.geometry.Rectangle2D(
                boards[0].getLayoutX(), boards[0].getLayoutY(), boards[0].getWidth(), boards[0].getHeight());
        javafx.geometry.Rectangle2D theirs = new javafx.geometry.Rectangle2D(
                boards[1].getLayoutX(), boards[1].getLayoutY(), boards[1].getWidth(), boards[1].getHeight());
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
        detectMyEffects(mine);
        renderer.drawBoard(boards[0], mine);
        renderer.drawOverflow(overflows[0], mine);
        preview.draw(renderer, mine);
        queue.draw(renderer, mine.pendingAttack());
        if (match.config().rule() == VersusRule.ITEM) item.update(mine);
        else item.setVisible(false);
        scores[0].setText(String.format("%06d", mine.score()));
        lines[0].setText(mine.totalClearedLines() + "줄 · " + match.config().rule().label() + " · " + match.config().difficulty().name());
        match.opponentSnapshot().ifPresentOrElse(snapshot -> {
            detectTheirTetrisEffects(snapshot);
            renderer.drawBoard(boards[1], snapshot);
            renderer.drawOverflow(overflows[1], snapshot);
            scores[1].setText(String.format("%06d", snapshot.score()));
            lines[1].setText(snapshot.totalClearedLines() + "줄");
            peerQueue.setText("상대 받을 공격 " + snapshot.pendingAttack().size() + " / "
                    + com.team10.tetris.game.versus.AttackLines.MAX_PENDING_LINES + "줄");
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

    private void drawWaitingOpponent() {
        GraphicsContext g = boards[1].getGraphicsContext2D();
        g.setFill(Color.web("#120C0A"));
        g.fillRect(0, 0, boards[1].getWidth(), boards[1].getHeight());
        scores[1].setText("------");
        lines[1].setText("--줄");
        peerQueue.setText("");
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
            clockCaption.setText("");
            clock.setText("");
        } else {
            long seconds = (remaining + 999) / 1000;
            clockCaption.setText("남은 시간");
            clock.setText(String.format("%02d:%02d", seconds / 60, seconds % 60));
        }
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
        if (clip != null) {
            designStage.fullBleed(clip.view());
            clip.view().setMouseTransparent(false);
        }
    }

    private void showOutcome(P2pMatch.Outcome outcome, VersusResult result) {
        overlayDim.setVisible(true);
        settingsButton.setDisable(true);
        chatButton.setDisable(true);
        if (chat != null && chat.isOpen()) chat.close();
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
            overlayButtons.add(leave);
        } else {
            panel = panel(440, 330);
            panel.getStyleClass().add("battle-match-result");
            Label eyebrow = BattleDesign.label("GAME OVER · P2P" + (match.config().rule() == VersusRule.ITEM ? " · 아이템 모드" : ""), "battle-caption");
            eyebrow.setAlignment(Pos.CENTER);
            BattleDesign.place(eyebrow, 0, 20, 440, 18);
            panel.getChildren().add(eyebrow);
            Label title = new Label(resultText(outcome, result));
            title.getStyleClass().addAll("p2p-result-title", outcome == P2pMatch.Outcome.WIN ? "p2p-result-win" : "p2p-result-other");
            title.setPrefWidth(440);
            title.setAlignment(Pos.CENTER);
            at(title, 0, 44);
            panel.getChildren().add(title);
            String reasonText = switch (result.reason()) {
                case FORFEIT -> outcome == P2pMatch.Outcome.WIN ? "상대가 기권했습니다." : "기권했습니다.";
                case TIME_UP -> "시간 종료 · 점수 비교";
                case TOPPED_OUT -> outcome == P2pMatch.Outcome.WIN ? "상대 보드가 가득 찼습니다." : "내 보드가 가득 찼습니다.";
                case DISCONNECTED -> "연결 끊김";
            };
            Label reason = BattleDesign.label(reasonText, "p2p-note");
            reason.setAlignment(Pos.CENTER);
            BattleDesign.place(reason, 0, 103, 440, 20);
            panel.getChildren().add(reason);
            String[] names = {playerName(true), playerName(false)};
            GameSnapshot[] snapshots = {match.mySnapshot(), match.opponentSnapshot().orElse(match.mySnapshot())};
            for (int i = 0; i < 2; i++) {
                boolean mineWins = outcome == P2pMatch.Outcome.WIN;
                boolean highlight = i == 0 ? mineWins : outcome == P2pMatch.Outcome.LOSE;
                Pane row = new Pane();
                row.getStyleClass().addAll("p2p-result-row", highlight ? "p2p-row-win" : "p2p-row-other");
                size(row, 392, 46);
                at(row, 24, 130 + 54 * i);
                Label name = new Label(names[i]);
                name.getStyleClass().add("p2p-result-name");
                BattleDesign.place(name, 14, 8, 139, 29);
                Label detail = new Label(scoreText(snapshots[i]));
                detail.getStyleClass().add("p2p-result-detail");
                BattleDesign.place(detail, 158, 8, 184, 29);
                Label verdict = BattleDesign.label(outcome == P2pMatch.Outcome.DRAW ? "DRAW" : highlight ? "WIN" : "LOSE", "battle-caption");
                verdict.getStyleClass().add("p2p-verdict");
                BattleDesign.place(verdict, 345, 8, 43, 29);
                row.getChildren().addAll(name, detail, verdict);
                panel.getChildren().add(row);
            }
            Button lobby = button("대기실로", 192, 44, 20);
            lobby.getStyleClass().add("p2p-primary");
            at(lobby, 24, 265);
            Button start = button("P2P 나가기", 192, 44, 20);
            at(start, 224, 265);
            start.setOnAction(event -> { timer.stop(); onLeaveAfterDisconnect.run(); });
            panel.getChildren().addAll(lobby, start);
            overlayButtons.add(lobby);
            overlayButtons.add(start);
        }
        com.team10.tetris.ui.GameView.applyV13Fonts(panel);
        if (panel.lookup(".p2p-result-title") instanceof Label title) title.setStyle(DISPLAY_FONT);
        overlayPanel = panel;
        fitOutcome();
        overlay.getChildren().setAll(panel);
        overlayButtons.get(0).requestFocus();
    }

    private void updateLayout() {
        BattleDesign.Layout selected = BattleDesign.layout(settings == null ? null : settings.getDisplayMode(), getWidth(), getHeight());
        if (layout == selected) return;
        layout = selected;
        battleDesign.fit(designStage, layout);
        boolean portrait = layout.portrait();
        character.layoutForBattle(portrait);
        double offset = layout.offset();
        double sideX = portrait ? 400 : 600 + offset;
        double myBoardX = portrait ? 24 : 260 + offset;
        double myBoardY = portrait ? 110 : 30;
        BattleDesign.board(frames[0], boards[0], myBoardX, myBoardY, portrait ? 34 : 28, 10);
        BattleDesign.board(frames[1], boards[1], sideX, portrait ? 536 : 96, portrait ? 15.4 : 16.8, 6);
        clearBanner.relocate(myBoardX + 20, myBoardY + 150);
        double mineHeaderX = portrait ? 24 : 40 + offset;
        BattleDesign.place(myNameLabel, mineHeaderX, portrait ? 16 : 28, 208, 18);
        BattleDesign.place(scores[0], mineHeaderX, portrait ? 31 : 44, 190, 41);
        BattleDesign.place(lines[0], mineHeaderX, portrait ? 72 : 92, 210, 18);
        BattleDesign.place(peerNameLabel, sideX, portrait ? 488 : 40, portrait ? 210 : 184, 18);
        BattleDesign.place(scores[1], sideX, portrait ? 502 : 55, 114, 34);
        BattleDesign.place(lines[1], sideX + 115, portrait ? 510 : 64, 56, 16);
        BattleDesign.place(waitingOpponent, sideX + 9, portrait ? 558 : 117, 140, 62);
        BattleDesign.place(peerQueue, sideX, portrait ? 858 : 450, 180, 16);
        double cardsX = portrait ? 400 : 40 + offset, cardsWidth = portrait ? 216 : 190;
        preview.fit(cardsX, portrait ? 110 : 124, cardsWidth, 84, 8);
        BattleDesign.place(queue, cardsX, portrait ? 294 : 308, cardsWidth, 177);
        queue.fit(cardsWidth, 177);
        double itemWidth = portrait ? 360 : 190;
        double itemHeight = portrait ? 48 : 86;
        BattleDesign.place(item, portrait ? 24 : 40 + offset, portrait ? 816 : 493, itemWidth, itemHeight);
        item.fit(itemWidth, itemHeight);
        BattleDesign.place(latencyChip, (portrait ? 497 : 797 + offset), portrait ? 18 : 30, 105, 32);
        BattleDesign.place(lagBox, portrait ? 250 : 797 + offset, portrait ? 80 : 65, 105, portrait ? 20 : 48);
        lagWarning.setText(portrait ? "연결이 느립니다." : "연결이 느립니다.\n네트워크 상태를 확인하세요.");
        BattleDesign.place(lagWarning, portrait ? 254 : 801 + offset, portrait ? 81 : 66, 98, portrait ? 18 : 45);
        lagWarning.setWrapText(true);
        BattleDesign.place(clockCaption, portrait ? 250 : 810 + offset, portrait ? 20 : 174, 134, 17);
        BattleDesign.place(clock, portrait ? 250 : 810 + offset, portrait ? 36 : 193, 133, 40);
        BattleDesign.place(settingsButton, portrait ? 514 : 810 + offset, portrait ? 66 : 126, 96, 34);
        if (chat != null) {
            chat.relocate(portrait ? 312 : sideX, portrait ? 718 : 479);
            chat.setVisible(!portrait || chat.isOpen());
            chatButton.setVisible(portrait);
            BattleDesign.place(chatButton, 416, 66, 86, 34);
        }
        overlay.setPrefSize(layout.width, layout.height);
        menuLayer.setPrefSize(layout.width, layout.height);
        if (menu != null) BattleDesign.place(menu, 0, 0, layout.width, layout.height);
        if (overlayPanel != null) fitOutcome();
        if (timer != null) redraw();
    }

    private void fitOutcome() {
        if (overlayPanel.getStyleClass().contains("battle-match-result")) {
            BattleDesign.fitResult(overlayPanel, overlayButtons, layout, "p2p-result-row", "p2p-result-name",
                    "p2p-result-detail", "p2p-verdict");
        } else BattleDesign.center(overlayPanel, layout);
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
