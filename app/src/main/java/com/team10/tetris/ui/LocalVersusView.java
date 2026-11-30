package com.team10.tetris.ui;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.input.GameKeyBindings;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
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
 * 두 보드에 대한 입력을 하나의 화면 필터에서 분배한다. 기록 저장 경로는 없다.
 * Final v2 V/W 시안을 창·전체 화면·세로 모드에 맞춰 배치한다.
 */
public final class LocalVersusView extends BorderPane {
    public static final Path KEY_FILE = Path.of(System.getProperty("user.home"),".team10-tetris","versus-keys.properties");
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private final VersusMatch match;
    private final BoardRenderer renderer;
    private final Canvas[] boards = {new Canvas(), new Canvas()};
    private final Canvas[] overflows = {CanvasBoardRenderer.overflowAbove(boards[0]), CanvasBoardRenderer.overflowAbove(boards[1])};
    private final BattleDesign.Preview[] previews = {new BattleDesign.Preview(), new BattleDesign.Preview()};
    private final BattleDesign.Queue[] queues = {new BattleDesign.Queue(), new BattleDesign.Queue()};
    private final BattleDesign.ItemCard[] items = {new BattleDesign.ItemCard(), new BattleDesign.ItemCard()};
    private final Label[] scores = new Label[2], lines = new Label[2], names = new Label[2];
    private final Region[] frames = {new Region(), new Region()};
    private final ClearBanner[] banners = {new ClearBanner(126,170,208),new ClearBanner(626,170,208)};
    private final Label clock = new Label(), clockCaption = new Label();
    private final Button pauseButton = button("Ⅱ  일시정지", 93, 32, this::togglePause);
    private final ScreenShake[] shake = {new ScreenShake(),new ScreenShake()};
    private java.util.function.BooleanSupplier screenShake = () -> true;
    private final GlowPulse[] glow = {new GlowPulse(),new GlowPulse()};
    private final int[] seenLandings = {-1,-1}, seenCleared = {-1,-1};
    private final AttackFx attackFx = new AttackFx();
    private final int[] seenAttack = new int[2];
    private java.util.function.IntSupplier attackVolume = () -> 100;
    private java.util.function.IntSupplier effectVolume = () -> 100;
    private final com.team10.tetris.audio.LandingSound[] landingSounds = {
            new com.team10.tetris.audio.LandingSound(() -> effectVolume.getAsInt()),
            new com.team10.tetris.audio.LandingSound(() -> effectVolume.getAsInt())};
    private final Set<KeyCode> held = new HashSet<>();
    private final Map<KeyCode,Integer> repeatAfterMs = new HashMap<>();
    private final Region overlayDim = new Region();
    private final Pane pauseOverlay = new Pane(), resultOverlay = new Pane();
    private final Button resume = new Button("게임 계속");
    private final Runnable restartAction, menuAction;
    private VersusKeyBindings keys;
    private boolean paused;
    private boolean finishedReported;
    private boolean resultShown;
    private Consumer<VersusResult> onFinished;
    private final AnimationTimer timer;
    private DesignStage designStage;
    private FinishClip finishClip;

    private BattleDesign battleDesign;
    private BattleDesign.Layout layout;
    private java.util.function.Supplier<com.team10.tetris.settings.DisplayMode> displayMode = () -> null;
    private Pane pausePanel, resultPanel;
    private VersusAi ai;
    private GameKeyBindings soloKeys;
    private final List<Button> pauseButtons = new ArrayList<>(), resultButtons = new ArrayList<>();

    public LocalVersusView(VersusMatch match, BoardRenderer renderer, Runnable restart, Runnable menu) {
        this(match,renderer,restart,menu,VersusKeyBindings.load(KEY_FILE));
    }
    public LocalVersusView(VersusMatch match, BoardRenderer renderer, Runnable restart, Runnable menu, VersusKeyBindings keys) {
        this.match=match; this.renderer=renderer;
        this.keys=Objects.requireNonNull(keys);
        this.restartAction=restart; this.menuAction=menu;
        AppFonts.apply(this);
        getStyleClass().add("local-versus");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/local-versus.css")).toExternalForm());

        List<Node> nodes = new ArrayList<>();
        for (PlayerSide side : PlayerSide.values()) {
            int i = side.ordinal();
            names[i] = BattleDesign.label("PLAYER " + (i + 1), "battle-caption");
            scores[i] = BattleDesign.label("", "battle-score");
            scores[i].setStyle(DISPLAY_FONT);
            lines[i] = BattleDesign.label("", "battle-detail");
            seenAttack[i] = match.attackSeq(side);
            nodes.addAll(List.of(frames[i], boards[i], overflows[i], names[i], scores[i], lines[i], previews[i], queues[i], items[i], banners[i]));
            BattleDesign.mouseControls(boards[i], command -> {
                if (!paused && match.result().isEmpty() && (ai == null || side != ai.side())) {
                    match.handle(side, command);
                    requestFocus();
                    redraw();
                }
            });
        }
        clock.getStyleClass().add("battle-score");
        clock.setStyle(DISPLAY_FONT);
        clock.setAlignment(Pos.CENTER);
        clockCaption.getStyleClass().add("battle-caption");
        clockCaption.setAlignment(Pos.CENTER);
        clockCaption.setText(match.config().rule().label() + " · " + match.config().difficulty().name());
        pauseButton.setId("battle-pause");
        nodes.addAll(List.of(clock, clockCaption, pauseButton, attackFx));
        overlayDim.getStyleClass().add("versus-overlay-dim");
        overlayDim.setVisible(false);
        buildPause();
        buildResult();
        DesignStage stage = new DesignStage();
        battleDesign = new BattleDesign(stage);
        stage.layer(nodes.toArray(Node[]::new));
        stage.fullBleed(overlayDim);
        stage.layer(pauseOverlay, resultOverlay).setPickOnBounds(false);
        designStage = stage;
        setFinishClip(MediaFinishClip.loadIfPresent());
        setCenter(stage);
        // 창이 세로 모양이면 Final v2 세로 시안(640×900) 배치로 바꾼다.
        widthProperty().addListener((o,old,width)->updateOrientation());
        heightProperty().addListener((o,old,height)->updateOrientation());
        applyLayout(BattleDesign.Layout.WINDOWED);

        setFocusTraversable(true);
        addEventFilter(KeyEvent.KEY_PRESSED,e->{
            if(finishClip!=null && finishClip.playing()) {
                if(e.getCode()==KeyCode.ENTER || e.getCode()==KeyCode.ESCAPE || e.getCode()==KeyCode.SPACE) finishClip.skip();
                e.consume(); return;
            }
            if(e.getCode()==KeyCode.ESCAPE) {
                if(!held.contains(e.getCode())) { togglePause(); held.add(e.getCode()); }
                e.consume(); return;
            }
            if (paused || resultShown) {
                List<Button> actions = paused ? pauseButtons : resultButtons;
                if (!actions.isEmpty() && BattleDesign.navigate(actions, e.getCode(), getScene())) e.consume();
                return;
            }
            int demo = com.team10.tetris.input.GameKeyInput.demoShortcut(e.getCode(),
                    e.isAltDown() || e.isControlDown() || e.isMetaDown() || e.isShiftDown());
            if (demo != 0 && match.requestDemo(demo)) { redraw(); e.consume(); return; }
            var input=inputFor(e.getCode());
            if(input.isPresent()) {
                var action=input.get();
                boolean first=held.add(e.getCode());
                if(first) {
                    match.handle(action.player(),action.command());
                    if(action.command()!=GameCommand.HARD_DROP && action.command()!=GameCommand.ROTATE && action.command()!=GameCommand.HOLD)
                        repeatAfterMs.put(e.getCode(),200);
                }
                redraw(); e.consume();
            }
        });
        addEventFilter(KeyEvent.KEY_RELEASED,e->{ held.remove(e.getCode()); repeatAfterMs.remove(e.getCode()); });
        timer=new AnimationTimer() {
            private long previous;
            public void handle(long now) {
                if(previous==0) previous=now;
                int elapsed=(int)Math.min(Integer.MAX_VALUE,(now-previous)/1_000_000);
                advanceFrame(elapsed);
                previous+=elapsed*1_000_000L; redraw();
            }
        };
        sceneProperty().addListener((o,oldScene,newScene)->{
            held.clear(); repeatAfterMs.clear();
            if(newScene==null) timer.stop(); else { timer.start(); requestFocus(); }
        });
        focusedProperty().addListener((o,oldValue,focused)->{if(!focused) { held.clear(); repeatAfterMs.clear(); }});
        redraw();
    }

    /** AI 대전의 사람 쪽은 설정에 저장된 1인 키를 쓴다. */
    public void setAi(VersusAi ai, GameKeyBindings soloKeys) {
        this.ai = Objects.requireNonNull(ai);
        this.soloKeys = Objects.requireNonNull(soloKeys);
        held.clear();
        repeatAfterMs.clear();
    }

    private Optional<VersusKeyBindings.Input> inputFor(KeyCode key) {
        if (ai == null) return keys.inputFor(key);
        return soloKeys.commandFor(key).map(command -> new VersusKeyBindings.Input(ai.side().opponent(), command));
    }

    /** 대전이 끝난 순간 한 번만 결과를 전달한다. 호출하지 않으면 아무 일도 하지 않는다. */
    public void setOnFinished(Consumer<VersusResult> onFinished) { this.onFinished=onFinished; }

    void advanceFrame(int elapsedMs) {
        match.advance(elapsedMs);
        for(int i=0;i<2;i++) { shake[i].advance(elapsedMs); glow[i].advance(elapsedMs); }
        if(ai!=null && !paused) ai.update(elapsedMs,match);
        if(!paused) for(KeyCode code:List.copyOf(held)) {
            if(!repeatAfterMs.containsKey(code)) continue;
            int until=repeatAfterMs.get(code)-elapsedMs;
            while(until<=0) {
                inputFor(code).ifPresent(input->match.handle(input.player(),input.command()));
                until+=100;
            }
            repeatAfterMs.put(code,until);
        }
    }

    private void togglePause() {
        if(match.result().isPresent()) return;
        paused=!paused; held.clear(); repeatAfterMs.clear();
        if(paused) match.pause(); else match.resume();
        pauseOverlay.setVisible(paused); overlayDim.setVisible(paused);
        pauseButton.setDisable(paused);
        if(paused) resume.requestFocus(); else requestFocus();
        redraw();
    }

    // ---- 화면 조각 ----

    public void setDisplayMode(java.util.function.Supplier<com.team10.tetris.settings.DisplayMode> displayMode) {
        this.displayMode = Objects.requireNonNull(displayMode);
        updateOrientation();
    }

    private void updateOrientation() {
        BattleDesign.Layout selected = BattleDesign.layout(displayMode.get(), getWidth(), getHeight());
        if (selected != layout) applyLayout(selected);
    }

    private void applyLayout(BattleDesign.Layout layout) {
        this.layout = layout;
        battleDesign.fit(designStage, layout);
        boolean portrait = layout.portrait();
        double offset = layout.offset();
        boolean itemMode = match.config().rule() == VersusRule.ITEM;
        for (int i = 0; i < 2; i++) {
            boolean left = i == 0;
            double boardX = portrait ? (left ? 24 : 340) : (left ? 40 : 650) + offset;
            double boardY = portrait ? 252 : 86;
            BattleDesign.board(frames[i], boards[i], boardX, boardY, portrait ? 25.76 : 25.2, 9);
            names[i].setAlignment(left ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
            scores[i].setAlignment(left ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
            lines[i].setAlignment(left ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
            BattleDesign.place(names[i], boardX, 13, frames[i].getPrefWidth(), 18);
            BattleDesign.place(scores[i], boardX, 28, frames[i].getPrefWidth(), 38);
            BattleDesign.place(lines[i], portrait ? boardX : boardX + (left ? 115 : 0), portrait ? 64 : 40,
                    portrait ? frames[i].getPrefWidth() : left ? 80 : 146, 16);
            double previewX = portrait ? boardX : (left ? 322 : 488) + offset;
            double previewWidth = portrait ? 104 : 150;
            previews[i].fit(previewX, portrait ? 92 : 86, previewWidth, portrait ? 70 : 84, portrait ? 7 : 8);
            double queueWidth = portrait ? 164 : 150, queueHeight = portrait ? 147 : 177;
            BattleDesign.place(queues[i], portrait ? boardX + 112 : previewX, portrait ? 92 : 270, queueWidth, queueHeight);
            queues[i].fit(queueWidth, queueHeight);
            if (itemMode) {
                double itemWidth = portrait ? 276 : 150;
                double itemHeight = portrait ? 48 : 86;
                BattleDesign.place(items[i], portrait ? boardX : previewX, portrait ? 794 : 455, itemWidth, itemHeight);
                items[i].fit(itemWidth, itemHeight);
            }
            banners[i].relocate(boardX + 26, boardY + 110);
        }
        BattleDesign.place(clockCaption, (layout.width - 180) / 2, 13, 180, 17);
        BattleDesign.place(clock, (layout.width - 140) / 2, 29, 140, 38);
        BattleDesign.place(pauseButton, (layout.width - 93) / 2, portrait ? (itemMode ? 850 : 800) : 580, 93, 32);
        BattleDesign.center(pausePanel, layout);
        if (resultPanel != null) fitResult();
        pauseOverlay.setPrefSize(layout.width, layout.height);
        resultOverlay.setPrefSize(layout.width, layout.height);
        redraw();
    }

    private void buildPause() {
        Pane panel=panel(360,320);
        Label title=new Label("일시정지"); title.getStyleClass().add("versus-pause-title"); title.setStyle(DISPLAY_FONT);
        title.setPrefWidth(356); title.setAlignment(Pos.CENTER); at(title,0,26);
        Label sub=new Label("두 사람 모두 멈춰 있습니다"); sub.getStyleClass().add("versus-pause-sub");
        sub.setPrefWidth(356); sub.setAlignment(Pos.CENTER); at(sub,0,82);
        resume.getStyleClass().addAll("versus-button","versus-primary"); resume.setStyle(DISPLAY_FONT);
        size(resume,280,48); at(resume,38,122); resume.setOnAction(e->togglePause());
        Button again=button("재시작",280,44,restartAction); at(again,38,182);
        Button back=button("메인 메뉴",280,44,menuAction); at(back,38,236);
        panel.getChildren().addAll(title,sub,resume,again,back);
        pauseButtons.addAll(List.of(resume, again, back));
        pausePanel=panel;
        at(panel,300,150);
        pauseOverlay.getChildren().add(panel);
        pauseOverlay.setPrefSize(960,640); pauseOverlay.setPickOnBounds(false); pauseOverlay.setVisible(false);
    }

    private void buildResult() {
        resultOverlay.setPrefSize(960,640); resultOverlay.setPickOnBounds(false); resultOverlay.setVisible(false);
    }

    /** 승패가 갈린 대전이 끝났을 때 결과 창 전에 재생할 영상. null이면 영상 없이 결과 창만 보여 준다. */
    public void setFinishClip(FinishClip clip) {
        if(finishClip!=null) designStage.getChildren().remove(finishClip.view());
        finishClip=clip;
        if (clip != null) {
            designStage.fullBleed(clip.view());
            clip.view().setMouseTransparent(false);
        }
    }

    private void showResult(VersusResult r) {
        if(finishClip!=null && !r.isDraw()) finishClip.play(()->showResultPanel(r));
        else showResultPanel(r);
    }

    /** 대전이 끝나면 승패와 점수를 보여 주고 다시 하기 / 메인 메뉴를 고르게 한다. */
    private void showResultPanel(VersusResult r) {
        Pane panel=panel(440,330);
        panel.getStyleClass().add("versus-result");
        Label eyebrow = BattleDesign.label("GAME OVER · " + match.config().rule().label(), "battle-caption");
        eyebrow.setAlignment(Pos.CENTER);
        BattleDesign.place(eyebrow, 0, 20, 440, 18);
        panel.getChildren().add(eyebrow);
        Label title=new Label(r.isDraw()?"무승부":"PLAYER "+(r.winner().ordinal()+1)+" 승리");
        title.getStyleClass().add("versus-result-title"); title.setStyle(DISPLAY_FONT);
        title.setPrefWidth(440); title.setAlignment(Pos.CENTER); at(title,0,44);
        panel.getChildren().add(title);
        for(PlayerSide side:PlayerSide.values()) {
            GameSnapshot s=match.snapshot(side);
            boolean winner=!r.isDraw() && r.winner()==side;
            Pane row=new Pane(); row.getStyleClass().addAll("versus-result-row",winner?"versus-result-win":"versus-result-other");
            size(row,392,46); at(row,24,130+54*side.ordinal());
            Label name=new Label("PLAYER "+(side.ordinal()+1)); name.getStyleClass().add("versus-result-name"); name.setStyle(DISPLAY_FONT); BattleDesign.place(name, 14, 8, 120, 29);
            Label detail=new Label("점수 "+String.format("%06d",s.score())+"  ·  삭제 "+s.totalClearedLines()+"줄");
            detail.getStyleClass().add("versus-result-detail"); BattleDesign.place(detail, 140, 8, 181, 29);
            Label verdict=new Label(r.isDraw()?"DRAW":winner?"WIN":"LOSE");
            verdict.getStyleClass().addAll("versus-result-verdict",winner?"versus-verdict-win":"versus-verdict-lose"); verdict.setStyle(DISPLAY_FONT);
            verdict.setAlignment(Pos.CENTER_RIGHT); BattleDesign.place(verdict, 326, 8, 50, 29);
            row.getChildren().addAll(name,detail,verdict);
            panel.getChildren().add(row);
        }
        Label note=new Label(r.reason() == VersusResult.Reason.TIME_UP ? "시간 종료 · 점수 비교" : "대전 종료 · 보드 판정");
        note.getStyleClass().add("versus-result-note");
        note.setAlignment(Pos.CENTER); size(note, 440, 20); at(note,0,103);
        Button again=button("다시 시작",192,44,restartAction); again.getStyleClass().add("versus-primary"); at(again,24,265);
        Button back=button("메인 메뉴",192,44,menuAction); at(back,224,265);
        panel.getChildren().addAll(note,again,back);
        resultPanel=panel;
        resultButtons.addAll(List.of(again, back));
        fitResult();
        resultOverlay.getChildren().setAll(panel);
        pauseOverlay.setVisible(false);
        pauseButton.setDisable(true);
        overlayDim.setVisible(true); resultOverlay.setVisible(true);
        again.requestFocus();
    }

    private void fitResult() {
        BattleDesign.fitResult(resultPanel, resultButtons, layout, "versus-result-row", "versus-result-name",
                "versus-result-detail", "versus-result-verdict");
    }

    private static Button button(String text,double width,double height,Runnable action) {
        Button button=new Button(text); button.getStyleClass().add("versus-button"); button.setStyle(DISPLAY_FONT);
        size(button,width,height); button.setOnAction(e->action.run());
        return button;
    }

    private static Pane panel(double width,double height) {
        Pane panel=new Pane(); panel.getStyleClass().add("versus-panel"); size(panel,width,height);
        Region highlight=new Region(); highlight.getStyleClass().add("versus-highlight"); size(highlight,width-4,1);
        panel.getChildren().add(highlight);
        for(double[] corner:new double[][]{{8,8},{width-12,8},{8,height-16},{width-12,height-16}}) {
            Circle rivet=new Circle(corner[0],corner[1],2,Color.web("#8a6a4a")); rivet.setMouseTransparent(true);
            panel.getChildren().add(rivet);
        }
        return panel;
    }

    private static void size(Region region,double width,double height) {
        region.setMinSize(width,height); region.setPrefSize(width,height); region.setMaxSize(width,height);
    }

    private static <T extends Node> T at(T node,double x,double y) { node.relocate(x,y); return node; }

    /** 이후 입력부터 새 키 바인딩을 사용한다. */
    public void setKeys(VersusKeyBindings changed) {
        keys=Objects.requireNonNull(changed); held.clear(); repeatAfterMs.clear();
    }

    /** 「화면 흔들림」 설정을 알려 주는 곳. 꺼져 있으면 보드가 흔들리지 않고 빛만 난다. 기본은 켜짐. */
    public void setScreenShake(java.util.function.BooleanSupplier screenShake) { this.screenShake=Objects.requireNonNull(screenShake); }

    /** 착지음 음량(0~100)을 알려 주는 곳. 설정과 연결한다. 기본은 100. */
    public void setEffectVolume(java.util.function.IntSupplier effectVolume) { this.effectVolume=Objects.requireNonNull(effectVolume); }

    /** 공격음 음량(0~100)을 알려 주는 곳. 설정과 연결한다. 기본은 100. */
    public void setAttackVolume(java.util.function.IntSupplier attackVolume) { this.attackVolume=Objects.requireNonNull(attackVolume); }

    /** 공격을 보낸 횟수가 바뀐 플레이어마다 연출과 효과음을 한 번 낸다. 대기 공격의 삽입·재그리기로는 내지 않는다. */
    private void showNewAttacks() {
        for(PlayerSide side:PlayerSide.values()) {
            int i=side.ordinal(), seq=match.attackSeq(side);
            if(seq==seenAttack[i]) continue;
            seenAttack[i]=seq;
            int lines=match.attackLines(side);
            attackFx.fire(boundsOf(boards[i]),boundsOf(boards[1-i]),lines);
            AttackSound.play(attackVolume.getAsInt(),lines,i==0);
        }
    }

    /** 보드 캔버스가 놓인 자리(연출 층과 같은 시안 좌표). 레이아웃이 바뀌어도 빛줄기가 보드를 따라간다. */
    private static javafx.geometry.Rectangle2D boundsOf(Canvas board) {
        return new javafx.geometry.Rectangle2D(board.getLayoutX(),board.getLayoutY(),board.getWidth(),board.getHeight());
    }

    /** 시연용: 4줄 이상 지우는 블록이 내려앉으면 그 보드만 크게 흔들고, 4줄 이상 사라지면 그 보드 안에서만 빛낸다. */
    private void tetrisEffects(PlayerSide side,GameSnapshot s) {
        int i=side.ordinal(), landings=match.landingCount(side), cleared=s.totalClearedLines();
        if(seenLandings[i]>=0 && landings!=seenLandings[i] && s.clearingRows().size()>=4)
            shake[i].start(ScreenShake.TETRIS_PX,ScreenShake.TETRIS_MS);
        if(seenCleared[i]>=0 && cleared-seenCleared[i]>=4) glow[i].startTetris();
        seenLandings[i]=landings; seenCleared[i]=cleared;
        boards[i].setTranslateY(screenShake.getAsBoolean()?shake[i].offsetY():0);
        boards[i].setEffect(glow[i].active()?new javafx.scene.effect.Glow(glow[i].level()):null);
    }

    public void redraw() {
        showNewAttacks();
        for(PlayerSide side:PlayerSide.values()) {
            int i=side.ordinal(); GameSnapshot s=match.snapshot(side);
            landingSounds[i].observe(match.landingCount(side));
            banners[i].update(match.clearBannerSeq(side),match.clearBanner(side));
            renderer.drawBoard(boards[i], s);
            renderer.drawOverflow(overflows[i], s);
            previews[i].draw(renderer, s);
            queues[i].draw(renderer, s.pendingAttack());
            if (match.config().rule() == VersusRule.ITEM) items[i].update(s);
            else items[i].setVisible(false);
            tetrisEffects(side,s);
            scores[i].setText(String.format("%06d", s.score()));
            lines[i].setText(s.totalClearedLines() + "줄");
        }
        long remaining = match.remainingTimeMs();
        long seconds = (remaining + 999) / 1000;
        clock.setText(remaining < 0 ? "--:--" : String.format("%02d:%02d", seconds / 60, seconds % 60));
        if(onFinished!=null && !finishedReported) match.result().ifPresent(r->{ finishedReported=true; onFinished.accept(r); });
        if(!resultShown) match.result().ifPresent(r->{ resultShown=true; showResult(r); });
    }
}
