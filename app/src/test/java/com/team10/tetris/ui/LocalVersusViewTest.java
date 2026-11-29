package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import com.team10.tetris.game.*;
import com.team10.tetris.game.versus.*;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import java.util.List;
import javafx.scene.input.*;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("ui")
class LocalVersusViewTest {
    @Test void bothPlayersReceiveInputPauseTogetherAndScreenCanBeReplaced() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL));
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            Scene scene=new Scene(root,960,640); root.applyCss(); root.layout();
            int first=match.snapshot(PlayerSide.PLAYER1).currentBlock().col();
            int second=match.snapshot(PlayerSide.PLAYER2).currentBlock().col();
            key(root,KeyCode.A); key(root,KeyCode.RIGHT);
            assertEquals(first-1,match.snapshot(PlayerSide.PLAYER1).currentBlock().col());
            assertEquals(second+1,match.snapshot(PlayerSide.PLAYER2).currentBlock().col());
            root.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.A,false,false,false,false));
            root.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.RIGHT,false,false,false,false));
            root.advanceFrame(200);
            assertEquals(first-3,match.snapshot(PlayerSide.PLAYER1).currentBlock().col());
            assertEquals(second+3,match.snapshot(PlayerSide.PLAYER2).currentBlock().col());
            key(root,KeyCode.ESCAPE);
            assertEquals(GameState.PAUSED,match.snapshot(PlayerSide.PLAYER1).state());
            assertEquals(GameState.PAUSED,match.snapshot(PlayerSide.PLAYER2).state());
            var before=match.snapshot(PlayerSide.PLAYER1); key(root,KeyCode.S); assertEquals(before,match.snapshot(PlayerSide.PLAYER1));
            key(root,KeyCode.ESCAPE); assertEquals(GameState.PLAYING,match.snapshot(PlayerSide.PLAYER2).state());
            root.redraw();
            root.resize(640,900); root.applyCss(); root.layout(); root.layout();
            var canvases=root.lookupAll("Canvas").stream().filter(n->n instanceof javafx.scene.canvas.Canvas c && c.getHeight()>200).toList();
            assertEquals(2,canvases.size());
            for(var canvas:canvases) assertTrue(canvas.localToScene(canvas.getBoundsInLocal()).getMaxX()<=640);
            root.resize(960,640); root.layout(); root.layout();
            var board=new Board(); var engine=new GameEngine(board,new Tetromino(TetrominoType.O,0,3));
            engine.receiveAttack(com.team10.tetris.game.versus.AttackLines.EMPTY);
            board.setCell(19,1,Board.GARBAGE);
            var renderer=new CanvasBoardRenderer(); var canvas=new javafx.scene.canvas.Canvas(100,200);
            renderer.drawBoard(canvas,engine.snapshot());
            var gray=canvas.snapshot(null,null).getPixelReader().getColor(15,195);
            assertEquals(CanvasBoardRenderer.GARBAGE.fill(),gray);
            var image=scene.snapshot(null);
            java.nio.file.Path out=java.nio.file.Path.of("build/ui-smoke/local-versus.png"); java.nio.file.Files.createDirectories(out.getParent());
            var png=new java.awt.image.BufferedImage(960,640,java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<640;y++) for(int x=0;x<960;x++) png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
            javax.imageio.ImageIO.write(png,"png",out.toFile());
            scene.setRoot(new StackPane());
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void showsOneResultPanelWithWorkingButtonsWhenTheMatchEnds() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(new VersusConfig(VersusRule.TIME_LIMIT,Difficulty.NORMAL,1));
            int[] clicks={0,0};
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->clicks[0]++,()->clicks[1]++,com.team10.tetris.input.VersusKeyBindings.defaults());
            new Scene(root,960,640); root.applyCss(); root.layout();
            root.redraw();
            assertTrue(root.lookupAll(".versus-result").isEmpty(),"진행 중에는 결과 창이 없다");
            root.advanceFrame(1100); root.redraw(); root.redraw();
            assertEquals(1,root.lookupAll(".versus-result").size(),"결과 창은 한 번만 뜬다");
            var buttons=root.lookupAll(".versus-result .button").stream().map(n->(Button)n).toList();
            assertEquals(List.of("▶ 재시작","메인 메뉴"),buttons.stream().map(Button::getText).toList());
            buttons.get(0).fire(); buttons.get(1).fire();
            assertArrayEquals(new int[]{1,1},clicks);
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void escapeShowsAndHidesThePausePanelAndTheViewHasNoScroll() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL));
            int[] clicks={0,0};
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->clicks[0]++,()->clicks[1]++,com.team10.tetris.input.VersusKeyBindings.defaults());
            new Scene(root,960,640); root.applyCss(); root.layout();
            assertTrue(root.lookupAll(".scroll-pane").isEmpty(),"대전 화면에 스크롤을 두지 않는다");
            var pauseTitle=(Label)root.lookup(".versus-pause-title");
            assertFalse(pauseTitle.getParent().isVisible() && pauseTitle.getParent().getParent().isVisible());
            key(root,KeyCode.ESCAPE);
            assertTrue(pauseTitle.getParent().getParent().isVisible(),"ESC로 일시정지 창이 뜬다");
            var buttons=root.lookupAll(".versus-pause-title").stream().findFirst().map(n->n.getParent().lookupAll(".button")).orElseThrow()
                    .stream().map(n->(Button)n).toList();
            assertEquals(List.of("▶ 계속 (ESC)","재시작","메인 메뉴"),buttons.stream().map(Button::getText).toList());
            buttons.get(1).fire(); buttons.get(2).fire();
            assertArrayEquals(new int[]{1,1},clicks);
            buttons.get(0).fire();
            assertFalse(pauseTitle.getParent().getParent().isVisible(),"계속을 누르면 닫힌다");
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    private static void key(LocalVersusView view,KeyCode code) {
        view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,"","",code,false,false,false,false));
        view.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED,"","",code,false,false,false,false));
    }

    @Test void pendingAttackLinesAreShownAsAPictureNextToTheBoard() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var config=VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL);
            var first=new GameEngine(new GameConfig(GameMode.NORMAL,Difficulty.NORMAL));
            var second=new GameEngine(new GameConfig(GameMode.NORMAL,Difficulty.NORMAL));
            var match=new LocalVersusMatch(config,first,second);
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            new Scene(root,960,640); root.applyCss(); root.layout();
            var canvas=root.pendingAttackCanvas(PlayerSide.PLAYER1);
            var background=canvas.snapshot(null,null).getPixelReader().getColor(40,10);
            var gapRow=new java.util.ArrayList<Boolean>(java.util.Collections.nCopies(Board.WIDTH,true)); gapRow.set(3,false);
            first.receiveAttack(new AttackLines(List.of(gapRow)));
            root.redraw();
            var reader=canvas.snapshot(null,null).getPixelReader();
            assertNotEquals(background,reader.getColor(4,163),"대기 줄은 맨 아래 칸에 회색으로 그려진다");
            assertEquals(background,reader.getColor(29,163),"빈칸 자리는 비어 있다");
            assertEquals(background,reader.getColor(40,10),"대기 줄이 없는 위쪽은 비어 있다");
            var other=root.pendingAttackCanvas(PlayerSide.PLAYER2).snapshot(null,null).getPixelReader();
            assertEquals(background,other.getColor(4,163),"상대(받은 공격 없음) 칸은 비어 있다");
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
}
