package com.team10.tetris.ui;

import java.nio.file.Path;
import java.util.*;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import com.team10.tetris.input.VersusKeyBindings;
import javafx.animation.AnimationTimer;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;

/** 두 보드에 대한 입력을 하나의 화면 필터에서 분배한다. 기록 저장 경로는 없다. */
public final class LocalVersusView extends BorderPane {
    public static final Path KEY_FILE = Path.of(System.getProperty("user.home"),".team10-tetris","versus-keys.properties");
    private final VersusMatch match;
    private final BoardRenderer renderer;
    private final Canvas[] boards = {new Canvas(220,440),new Canvas(220,440)};
    private final Canvas[] next = {new Canvas(100,80),new Canvas(100,80)};
    private final Canvas[] hold = {new Canvas(100,80),new Canvas(100,80)};
    private final Canvas[] pending = {new Canvas(70,70),new Canvas(70,70)};
    private final Label[] scores = {new Label(),new Label()};
    private final Label status = new Label();
    private final Set<KeyCode> held = new HashSet<>();
    private final Map<KeyCode,Integer> repeatAfterMs = new HashMap<>();
    private VersusKeyBindings keys;
    private boolean paused;
    private boolean finishedReported;
    private boolean resultShown;
    private final StackPane center;
    private final Runnable restartAction, menuAction;
    private java.util.function.Consumer<VersusResult> onFinished;
    private final AnimationTimer timer;

    public LocalVersusView(VersusMatch match, BoardRenderer renderer, Runnable restart, Runnable menu) {
        this(match,renderer,restart,menu,VersusKeyBindings.load(KEY_FILE));
    }
    public LocalVersusView(VersusMatch match, BoardRenderer renderer, Runnable restart, Runnable menu, VersusKeyBindings keys) {
        this.match=match; this.renderer=renderer;
        this.keys=Objects.requireNonNull(keys);
        AppFonts.apply(this);
        getStyleClass().add("local-versus");
        getStylesheets().add(Objects.requireNonNull(getClass().getResource("/com/team10/tetris/local-versus.css")).toExternalForm());
        HBox players=new HBox(24); players.setAlignment(Pos.CENTER);
        for(PlayerSide side:PlayerSide.values()) {
            int i=side.ordinal();
            VBox info=new VBox(4,new Label("NEXT"),next[i],new Label("HOLD"),hold[i],new Label("받은 공격"),pending[i]);
            HBox area=new HBox(8,boards[i],info);
            VBox player=new VBox(8,new Label("PLAYER "+(i+1)),scores[i],area); players.getChildren().add(player);
        }
        center=new StackPane(players); setCenter(center);
        restartAction=restart; menuAction=menu;
        // 스크롤 없이 창 크기에 맞춰 칸 크기를 줄이고 늘린다.
        center.layoutBoundsProperty().addListener((o,oldBounds,bounds)->{
            double cell=Math.max(8,Math.min(32,Math.min((bounds.getWidth()-240)/20,(bounds.getHeight()-70)/20)));
            for(Canvas board:boards) { board.setWidth(cell*Board.WIDTH); board.setHeight(cell*Board.HEIGHT); }
            redraw();
        });
        Button pause=new Button("일시정지 / 계속 (ESC)"); pause.setOnAction(e->togglePause());
        Button configure=new Button("2인 키 설정"); configure.setOnAction(e->configureKeys());
        Button again=new Button("재시작"); again.setOnAction(e->restart.run());
        Button back=new Button("메인 메뉴"); back.setOnAction(e->menu.run());
        setTop(status); setBottom(new javafx.scene.layout.FlowPane(12,8,pause,configure,again,back));
        setFocusTraversable(true);
        addEventFilter(KeyEvent.KEY_PRESSED,e->{
            if(e.getCode()==KeyCode.ESCAPE) {
                if(!held.contains(e.getCode())) { togglePause(); held.add(e.getCode()); }
                e.consume(); return;
            }
            var input=keys.inputFor(e.getCode());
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
    public void setOnFinished(java.util.function.Consumer<VersusResult> onFinished) { this.onFinished=onFinished; }
    void advanceFrame(int elapsedMs) {
        match.advance(elapsedMs);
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
        paused=!paused; held.clear(); repeatAfterMs.clear(); if(paused) match.pause(); else match.resume(); redraw(); requestFocus();
    }
    private void configureKeys() {
        if(!paused && match.result().isEmpty()) togglePause();
        VersusKeyDialog.show(getScene().getWindow(),keys,KEY_FILE).ifPresent(changed->keys=changed);
        held.clear(); requestFocus();
    }
    /** 대전이 끝나면 가운데에 승패와 점수를 보여 주고 다시 하기 / 메인 메뉴를 고르게 한다. */
    private void showResult(VersusResult r) {
        Label title=new Label(r.isDraw()?"무승부":"PLAYER "+(r.winner().ordinal()+1)+" 승리");
        title.getStyleClass().add("versus-result-title");
        VBox box=new VBox(10,title);
        for(PlayerSide side:PlayerSide.values()) {
            GameSnapshot s=match.snapshot(side);
            box.getChildren().add(new Label("PLAYER "+(side.ordinal()+1)+"  점수 "+s.score()+" · 삭제 "+s.totalClearedLines()+"줄"));
        }
        Button again=new Button("다시 하기"); again.setOnAction(e->restartAction.run());
        Button back=new Button("메인 메뉴"); back.setOnAction(e->menuAction.run());
        HBox buttons=new HBox(12,again,back); buttons.setAlignment(Pos.CENTER);
        box.getChildren().add(buttons);
        box.setAlignment(Pos.CENTER); box.setMaxSize(Region.USE_PREF_SIZE,Region.USE_PREF_SIZE);
        box.getStyleClass().add("versus-result");
        center.getChildren().add(box);
        again.requestFocus();
    }
    public void redraw() {
        for(PlayerSide side:PlayerSide.values()) {
            int i=side.ordinal(); GameSnapshot s=match.snapshot(side);
            renderer.drawBoard(boards[i],s); renderer.drawNext(next[i],s); renderer.drawHold(hold[i],s); renderer.drawPendingAttack(pending[i],s.pendingAttack());
            scores[i].setText("점수 "+s.score()+" · 삭제 "+s.totalClearedLines()+"줄");
        }
        if(onFinished!=null && !finishedReported) match.result().ifPresent(r->{ finishedReported=true; onFinished.accept(r); });
        if(!resultShown) match.result().ifPresent(r->{ resultShown=true; showResult(r); });
        status.setText(match.result().map(r->r.isDraw()?"무승부":"PLAYER "+(r.winner().ordinal()+1)+" 승리").orElse(
                paused?"일시정지":match.config().rule().label()+(match.remainingTimeMs()<0?"":" · 남은 시간 "+((match.remainingTimeMs()+999)/1000)+"초")));
    }
}
