package com.team10.tetris.ui;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.input.VersusKeyBindings;

import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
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
 * 두 보드에 대한 입력을 하나의 화면 필터에서 분배한다. 기록 저장 경로는 없다.
 * V12 Wall Siege C1~C3(대전 · 결과 · 일시정지) 시안(960x640)을 창 크기에 맞춰 확대·축소한다. 스크롤을 쓰지 않는다.
 */
public final class LocalVersusView extends BorderPane {
    public static final Path KEY_FILE = Path.of(System.getProperty("user.home"),".team10-tetris","versus-keys.properties");
    private static final String DISPLAY_FONT = "-fx-font-family: 'Black Han Sans';";
    private static final GameCommand[] KEY_ORDER = {GameCommand.LEFT, GameCommand.RIGHT, GameCommand.ROTATE,
            GameCommand.DOWN, GameCommand.HARD_DROP, GameCommand.HOLD};
    private static final double GAUGE_INNER = 417;

    private final VersusMatch match;
    private final BoardRenderer renderer;
    private final Canvas[] boards = {new Canvas(200,400),new Canvas(200,400)};
    private final Canvas[] next = {new Canvas(84,84),new Canvas(84,84)};
    private final Canvas[] hold = {new Canvas(84,84),new Canvas(84,84)};
    private final Region[] gaugeFill = {new Region(),new Region()};
    private final Label[] gaugeText = {new Label(),new Label()};
    private final Label[] scores = {new Label(),new Label()};
    private final ClearBanner[] banners = {new ClearBanner(126,170,208),new ClearBanner(626,170,208)};
    private final Label clock = new Label(), clockCaption = new Label();
    private final Pane keyRow = new Pane();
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
    private final Button resume = new Button("▶ 계속 (ESC)");
    private final Runnable restartAction, menuAction;
    private VersusKeyBindings keys;
    private boolean paused;
    private boolean finishedReported;
    private boolean resultShown;
    private Consumer<VersusResult> onFinished;
    private final AnimationTimer timer;
    private DesignStage designStage;
    private FinishClip finishClip;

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

        List<Node> nodes=new ArrayList<>();
        for(PlayerSide side:PlayerSide.values()) {
            int i=side.ordinal(); double x=i==0?120:620;
            Label name=at(display(new Label("PLAYER "+(i+1)),"versus-player"),x,26);
            scores[i].getStyleClass().add("versus-score");
            at(scores[i],x,56);
            Region frame=at(new Region(),x,84);
            frame.getStyleClass().add("versus-board-frame");
            size(frame,220,420); frame.setMouseTransparent(true);
            at(boards[i],x+6,90);
            Pane nextPanel=sidePanel("NEXT",next[i],i==0?6:848,84);
            Pane holdPanel=sidePanel("HOLD",hold[i],i==0?6:848,244);
            Region gauge=at(new Region(),i==0?350:598,84);
            gauge.getStyleClass().add("versus-gauge"); size(gauge,16,420);
            Pane gaugeBox=new Pane(); gaugeBox.setMouseTransparent(true); at(gaugeBox,gauge.getLayoutX(),gauge.getLayoutY());
            size(gaugeBox,16,420);
            gaugeFill[i].getStyleClass().add("versus-gauge-fill");
            gaugeBox.getChildren().add(gaugeFill[i]);
            for(int tick=1;tick<10;tick++) {
                Region mark=at(new Region(),1.5,1.5+GAUGE_INNER*tick/10.0);
                mark.getStyleClass().add("versus-gauge-tick"); size(mark,12,1);
                gaugeBox.getChildren().add(mark);
            }
            gaugeText[i].getStyleClass().add("versus-gauge-text");
            gaugeText[i].setPrefWidth(60); gaugeText[i].setAlignment(Pos.TOP_CENTER);
            gaugeText[i].setWrapText(true);
            at(gaugeText[i],(i==0?358:606)-30,512);
            nodes.addAll(List.of(name,scores[i],frame,boards[i],nextPanel,holdPanel,gauge,gaugeBox,gaugeText[i]));
        }
        nodes.addAll(List.of(banners));
        for(PlayerSide side:PlayerSide.values()) seenAttack[side.ordinal()]=match.attackSeq(side);
        nodes.addAll(centerPanel());
        nodes.addAll(rulesPanel());
        Label escHint=new Label("ESC 양쪽 일시정지");
        escHint.getStyleClass().add("versus-hint");
        escHint.setPrefWidth(200); escHint.setAlignment(Pos.TOP_CENTER);
        at(escHint,382,596);
        nodes.add(escHint);
        nodes.add(keyRow);
        nodes.add(attackFx); // 가운데 판 위로 날아가도록 맨 위에
        drawKeyRow();

        Region sky=new Region(); sky.getStyleClass().add("versus-sky"); sky.setEffect(new GaussianBlur(4)); sky.setCache(true);
        Region wall=new Region(); wall.getStyleClass().add("versus-wall"); wall.setEffect(new GaussianBlur(4)); wall.setCache(true);
        Region dim=new Region(); dim.getStyleClass().add("versus-dim");
        overlayDim.getStyleClass().add("versus-overlay-dim"); overlayDim.setVisible(false);
        buildPause(); buildResult();
        DesignStage stage=new DesignStage();
        stage.fullBleed(sky); stage.fullBleed(wall); stage.fullBleed(dim);
        stage.layer(nodes.toArray(new Node[0]));
        stage.fullBleed(overlayDim);
        stage.layer(pauseOverlay,resultOverlay);
        designStage=stage;
        setFinishClip(MediaFinishClip.loadIfPresent());
        setCenter(stage);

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
            var input=this.keys.inputFor(e.getCode());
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

    /** 대전이 끝난 순간 한 번만 결과를 전달한다. 호출하지 않으면 아무 일도 하지 않는다. */
    public void setOnFinished(Consumer<VersusResult> onFinished) { this.onFinished=onFinished; }

    void advanceFrame(int elapsedMs) {
        match.advance(elapsedMs);
        for(int i=0;i<2;i++) { shake[i].advance(elapsedMs); glow[i].advance(elapsedMs); }
        if(!paused) for(KeyCode code:List.copyOf(held)) {
            if(!repeatAfterMs.containsKey(code)) continue;
            int until=repeatAfterMs.get(code)-elapsedMs;
            while(until<=0) {
                keys.inputFor(code).ifPresent(input->match.handle(input.player(),input.command()));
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
        if(paused) resume.requestFocus(); else requestFocus();
        redraw();
    }

    // ---- 화면 조각 ----

    private Pane sidePanel(String title,Canvas canvas,double x,double y) {
        Pane panel=panel(104,150);
        Label caption=at(new Label(title),10,8); caption.getStyleClass().add("versus-caption-small");
        at(canvas,10,28);
        panel.getChildren().addAll(caption,canvas);
        return at(panel,x,y);
    }

    private List<Node> centerPanel() {
        Pane panel=panel(200,190);
        Label chip=new Label(); chip.getStyleClass().add("versus-chip"); chip.setId("versus-rule-chip");
        chip.setText("● "+match.config().rule().label());
        size(chip,120,26); chip.setAlignment(Pos.CENTER); at(chip,38,12);
        clockCaption.getStyleClass().add("versus-caption"); center(clockCaption,52);
        clock.getStyleClass().add("versus-clock"); clock.setStyle(DISPLAY_FONT); center(clock,70);
        Label level=new Label(match.config().difficulty().toString().toUpperCase()+" · 공통 난이도");
        level.getStyleClass().add("versus-level"); center(level,136);
        Label vs=new Label("VS"); vs.getStyleClass().add("versus-vs"); vs.setStyle(DISPLAY_FONT); center(vs,154);
        panel.getChildren().addAll(chip,clockCaption,clock,level,vs);
        return List.of(at(panel,382,84));
    }

    private List<Node> rulesPanel() {
        Pane panel=panel(200,214);
        Label title=at(new Label("공격 규칙"),12,10); title.getStyleClass().add("versus-caption");
        Label text=new Label("2줄 이상 자연 완성 → 그 줄 수만큼 상대에게\n\n받은 줄은 다음 블록 생성 직전에 아래에 추가\n\n대기 최대 10줄 · 회색 칸으로 표시");
        text.getStyleClass().add("versus-rules"); text.setWrapText(true); text.setPrefWidth(172);
        at(text,12,32);
        panel.getChildren().addAll(title,text);
        return List.of(at(panel,382,290));
    }

    private void drawKeyRow() {
        keyRow.getChildren().clear();
        for(PlayerSide side:PlayerSide.values()) {
            double x=side==PlayerSide.PLAYER1?40:618;
            for(GameCommand command:KEY_ORDER) {
                String text=KeyText.of(keys.keyFor(new VersusKeyBindings.Input(side,command)));
                double width=KeyText.isShort(text)?30:52;
                Label cap=new Label(text); cap.getStyleClass().add("versus-key");
                size(cap,width,28); cap.setAlignment(Pos.CENTER); at(cap,x,588);
                keyRow.getChildren().add(cap);
                x+=width+8;
            }
        }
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
        if(clip!=null) designStage.fullBleed(clip.view());
    }

    private void showResult(VersusResult r) {
        if(finishClip!=null && !r.isDraw()) finishClip.play(()->showResultPanel(r));
        else showResultPanel(r);
    }

    /** 대전이 끝나면 승패와 점수를 보여 주고 다시 하기 / 메인 메뉴를 고르게 한다. */
    private void showResultPanel(VersusResult r) {
        Pane panel=panel(500,380);
        panel.getStyleClass().add("versus-result");
        Label title=new Label(r.isDraw()?"무승부":"PLAYER "+(r.winner().ordinal()+1)+" 승리");
        title.getStyleClass().add("versus-result-title"); title.setStyle(DISPLAY_FONT);
        title.setPrefWidth(496); title.setAlignment(Pos.CENTER); at(title,0,50);
        panel.getChildren().add(title);
        for(PlayerSide side:PlayerSide.values()) {
            GameSnapshot s=match.snapshot(side);
            boolean winner=!r.isDraw() && r.winner()==side;
            Pane row=new Pane(); row.getStyleClass().addAll("versus-result-row",winner?"versus-result-win":"versus-result-other");
            size(row,440,60); at(row,28,148+72*side.ordinal());
            Label name=new Label("PLAYER "+(side.ordinal()+1)); name.getStyleClass().add("versus-result-name"); name.setStyle(DISPLAY_FONT); at(name,16,15);
            Label detail=new Label("점수 "+String.format("%06d",s.score())+"  ·  삭제 "+s.totalClearedLines()+"줄");
            detail.getStyleClass().add("versus-result-detail"); at(detail,168,18);
            Label verdict=new Label(r.isDraw()?"DRAW":winner?"WIN":"LOSE");
            verdict.getStyleClass().addAll("versus-result-verdict",winner?"versus-verdict-win":"versus-verdict-lose"); verdict.setStyle(DISPLAY_FONT);
            verdict.setPrefWidth(64); verdict.setAlignment(Pos.TOP_RIGHT); at(verdict,358,15);
            row.getChildren().addAll(name,detail,verdict);
            panel.getChildren().add(row);
        }
        Label note=new Label("점수가 같으면 무승부로 표시합니다. 대전 결과는 스코어보드에 저장하지 않습니다.");
        note.getStyleClass().add("versus-result-note"); at(note,28,298);
        Button again=button("▶ 재시작",212,44,restartAction); again.getStyleClass().add("versus-primary"); at(again,28,320);
        Button back=button("메인 메뉴",212,44,menuAction); at(back,256,320);
        panel.getChildren().addAll(note,again,back);
        at(panel,230,110);
        resultOverlay.getChildren().setAll(panel);
        pauseOverlay.setVisible(false);
        overlayDim.setVisible(true); resultOverlay.setVisible(true);
        again.requestFocus();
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

    private static void center(Label label,double y) {
        label.setPrefWidth(196); label.setAlignment(Pos.TOP_CENTER); at(label,0,y);
    }

    private static void size(Region region,double width,double height) {
        region.setMinSize(width,height); region.setPrefSize(width,height); region.setMaxSize(width,height);
    }

    private static <T extends Node> T at(T node,double x,double y) { node.relocate(x,y); return node; }

    private static Label display(Label label,String styleClass) {
        label.getStyleClass().add(styleClass); label.setStyle(DISPLAY_FONT); return label;
    }

    /** 키 설정이 바뀐 뒤 화면 아래 키캡을 다시 그린다. */
    public void setKeys(VersusKeyBindings changed) {
        keys=Objects.requireNonNull(changed); held.clear(); repeatAfterMs.clear(); drawKeyRow();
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
            renderer.drawBoard(boards[i],s); renderer.drawNext(next[i],s); renderer.drawHold(hold[i],s);
            tetrisEffects(side,s);
            scores[i].setText("점수 "+String.format("%06d",s.score())+"  ·  삭제 "+s.totalClearedLines()+"줄");
            int pending=Math.min(AttackLines.MAX_PENDING_LINES,s.pendingAttack().size());
            double height=GAUGE_INNER*pending/AttackLines.MAX_PENDING_LINES;
            size(gaugeFill[i],12,height); at(gaugeFill[i],1.5,1.5+GAUGE_INNER-height);
            gaugeText[i].setText("받은 공격\n"+pending+" / "+AttackLines.MAX_PENDING_LINES);
        }
        long remaining=match.remainingTimeMs();
        if(remaining<0) { clockCaption.setText("시간 제한 없음"); clock.setText("--:--"); }
        else { long seconds=(remaining+999)/1000; clockCaption.setText("남은 시간"); clock.setText(String.format("%02d:%02d",seconds/60,seconds%60)); }
        if(onFinished!=null && !finishedReported) match.result().ifPresent(r->{ finishedReported=true; onFinished.accept(r); });
        if(!resultShown) match.result().ifPresent(r->{ resultShown=true; showResult(r); });
    }
}
