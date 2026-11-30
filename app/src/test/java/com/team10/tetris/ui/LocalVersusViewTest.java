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
    @Test void ordinaryLandingAndOneLineClearAlsoUseSharedFeedback() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            for (int rows : new int[]{0,1}) {
                var board=new Board();
                if(rows==1) for(int col=0;col<Board.WIDTH;col++)
                    if(col<3 || col>6) board.setCell(19,col,1);
                var first=new GameEngine(board,new Tetromino(rows==0?TetrominoType.O:TetrominoType.I,rows==0?18:19,3));
                var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL),first,new GameEngine(GameConfig.DEFAULT));
                var view=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
                view.setFinishClip(null);
                new Scene(view,960,640); view.applyCss(); view.layout(); view.redraw();
                var boards=view.lookupAll("Canvas").stream()
                        .filter(n->n instanceof javafx.scene.canvas.Canvas c && c.getHeight()>200)
                        .sorted(java.util.Comparator.comparingDouble(javafx.scene.Node::getLayoutX)).toList();
                first.hardDrop(); view.redraw(); view.advanceFrame(10); view.redraw();
                assertNotEquals(0,boards.get(0).getTranslateY(),"일반 착지와 1줄 삭제도 흔들린다");
                assertEquals(0,boards.get(1).getTranslateY(),"상대 보드는 흔들리지 않는다");
                if(rows==1) {
                    first.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS); view.redraw();
                    assertInstanceOf(javafx.scene.effect.Glow.class,boards.get(0).getEffect());
                    assertNull(boards.get(1).getEffect());
                }
                view.getScene().setRoot(new StackPane());
            }
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void bothPlayersReceiveInputPauseTogetherAndScreenCanBeReplaced() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL));
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            root.setFinishClip(null);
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
            assertEquals(CanvasBoardRendererTest.artworkCenter(BlockArtwork.GARBAGE, 10,
                    CanvasBoardRenderer.BOARD_BACKGROUND), gray);
            var image=scene.snapshot(null);
            java.nio.file.Path out=java.nio.file.Path.of("build/ui-smoke/local-versus.png"); java.nio.file.Files.createDirectories(out.getParent());
            var png=new java.awt.image.BufferedImage(960,640,java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<640;y++) for(int x=0;x<960;x++) png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
            javax.imageio.ImageIO.write(png,"png",out.toFile());
            scene.setRoot(new StackPane());
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void clearingFourLinesShakesAndGlowsOnlyThatPlayersBoard() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var cfg=VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL);
            var gc=new GameConfig(GameMode.NORMAL,Difficulty.NORMAL);
            var first=new GameEngine(gc); var second=new GameEngine(gc);
            var match=new LocalVersusMatch(cfg,first,second);
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            root.setFinishClip(null);
            new Scene(root,960,640); root.applyCss(); root.layout();
            var boards=root.lookupAll("Canvas").stream().filter(n->n instanceof javafx.scene.canvas.Canvas c && c.getHeight()>200).toList();
            root.redraw();
            assertEquals(0,boards.get(0).getTranslateY());
            for(int row=16;row<Board.HEIGHT;row++) for(int col=1;col<Board.WIDTH;col++) first.getBoard().setCell(row,col,1);
            first.setCurrentBlock(new Tetromino(TetrominoType.I,12,0));
            first.rotateClockwise(); first.hardDrop();
            boolean shook=false;
            for(int i=0;i<20;i++){ root.advanceFrame(10); root.redraw(); shook|=boards.get(0).getTranslateY()!=0; }
            assertTrue(shook,"4줄 삭제 블록이 내려앉으면 그 보드가 흔들린다");
            assertEquals(0,boards.get(1).getTranslateY(),"상대 보드는 흔들리지 않는다");
            first.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
            root.redraw();
            assertInstanceOf(javafx.scene.effect.Glow.class,boards.get(0).getEffect(),"4줄이 사라지면 그 보드가 빛난다");
            assertNull(boards.get(1).getEffect());
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void turningScreenShakeOffKeepsTheBoardStillButStillGlows() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var gc=new GameConfig(GameMode.NORMAL,Difficulty.NORMAL);
            var first=new GameEngine(gc);
            var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL),first,new GameEngine(gc));
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            root.setFinishClip(null);
            root.setScreenShake(()->false);
            new Scene(root,960,640); root.applyCss(); root.layout();
            var board=root.lookupAll("Canvas").stream().filter(n->n instanceof javafx.scene.canvas.Canvas c && c.getHeight()>200).toList().get(0);
            root.redraw();
            for(int row=16;row<Board.HEIGHT;row++) for(int col=1;col<Board.WIDTH;col++) first.getBoard().setCell(row,col,1);
            first.setCurrentBlock(new Tetromino(TetrominoType.I,12,0));
            first.rotateClockwise(); first.hardDrop();
            for(int i=0;i<20;i++){ root.advanceFrame(10); root.redraw(); assertEquals(0,board.getTranslateY(),"흔들림 설정이 꺼져 있으면 보드는 움직이지 않는다"); }
            first.advanceClear(GameEngine.LINE_CLEAR_DURATION_MS);
            root.redraw();
            assertInstanceOf(javafx.scene.effect.Glow.class,board.getEffect(),"빛 연출은 그대로 난다");
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void eachPlayerHasAnIndependentHoldKey() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL));
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            root.setFinishClip(null);
            new Scene(root,960,640); root.applyCss(); root.layout();
            assertNull(match.snapshot(PlayerSide.PLAYER1).holdBlock());
            key(root,KeyCode.Q);
            assertNotNull(match.snapshot(PlayerSide.PLAYER1).holdBlock(),"1P는 Q로 보관");
            assertNull(match.snapshot(PlayerSide.PLAYER2).holdBlock(),"2P는 영향 없음");
            key(root,KeyCode.SLASH);
            assertNotNull(match.snapshot(PlayerSide.PLAYER2).holdBlock(),"2P는 /로 보관");
            root.redraw();
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void reportsTheFinishedMatchExactlyOnce() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(new VersusConfig(VersusRule.TIME_LIMIT,Difficulty.NORMAL,1));
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            root.setFinishClip(null);
            var reported=new java.util.ArrayList<VersusResult>();
            root.setOnFinished(reported::add);
            root.advanceFrame(500); root.redraw();
            assertTrue(reported.isEmpty());
            root.advanceFrame(600); root.redraw(); root.redraw();
            assertEquals(1,reported.size());
            assertEquals(VersusResult.Reason.TIME_UP,reported.get(0).reason());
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
            root.setFinishClip(null);
            new Scene(root,960,640); root.applyCss(); root.layout();
            root.redraw();
            assertTrue(root.lookupAll(".versus-result").isEmpty(),"진행 중에는 결과 창이 없다");
            root.advanceFrame(1100); root.redraw(); root.redraw();
            assertEquals(1,root.lookupAll(".versus-result").size(),"결과 창은 한 번만 뜬다");
            var buttons=root.lookupAll(".versus-result .button").stream().map(n->(Button)n).toList();
            assertEquals(List.of("다시 시작","메인 메뉴"),buttons.stream().map(Button::getText).toList());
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
            root.setFinishClip(null);
            new Scene(root,960,640); root.applyCss(); root.layout();
            assertTrue(root.lookupAll(".scroll-pane").isEmpty(),"대전 화면에 스크롤을 두지 않는다");
            var pauseTitle=(Label)root.lookup(".versus-pause-title");
            assertFalse(pauseTitle.getParent().isVisible() && pauseTitle.getParent().getParent().isVisible());
            key(root,KeyCode.ESCAPE);
            assertTrue(pauseTitle.getParent().getParent().isVisible(),"ESC로 일시정지 창이 뜬다");
            var buttons=root.lookupAll(".versus-pause-title").stream().findFirst().map(n->n.getParent().lookupAll(".button")).orElseThrow()
                    .stream().map(n->(Button)n).toList();
            assertEquals(List.of("게임 계속","재시작","메인 메뉴"),buttons.stream().map(Button::getText).toList());
            buttons.get(1).fire(); buttons.get(2).fire();
            assertArrayEquals(new int[]{1,1},clicks);
            buttons.get(0).fire();
            assertFalse(pauseTitle.getParent().getParent().isVisible(),"계속을 누르면 닫힌다");
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    /** 영상을 흉내 내는 재생기: play를 부르면 끝낼 때까지 멈춰 있다. */
    private static final class FakeClip implements FinishClip {
        final javafx.scene.layout.StackPane view=new javafx.scene.layout.StackPane();
        Runnable done; int played;
        public javafx.scene.layout.Region view() { return view; }
        public void play(Runnable onDone) { played++; done=onDone; }
        public boolean playing() { return done!=null; }
        public void skip() { Runnable d=done; done=null; if(d!=null) d.run(); }
    }
    @Test void clipPlaysBeforeTheResultOnlyForADecidedMatchAndCanBeSkipped() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var engineA=new GameEngine(new GameConfig(GameMode.NORMAL,Difficulty.NORMAL));
            var engineB=new GameEngine(new GameConfig(GameMode.NORMAL,Difficulty.NORMAL));
            var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL),engineA,engineB);
            var clip=new FakeClip();
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            root.setFinishClip(clip);
            new Scene(root,960,640); root.applyCss(); root.layout();
            for(int i=0;i<400 && match.result().isEmpty();i++) match.handle(PlayerSide.PLAYER1,GameCommand.HARD_DROP);
            assertTrue(match.result().isPresent() && !match.result().get().isDraw(),"한쪽이 쌓여 져서 승패가 갈린다");
            root.redraw();
            assertEquals(1,clip.played,"결과 창 전에 영상을 한 번 재생한다");
            assertTrue(root.lookupAll(".versus-result").isEmpty(),"영상이 끝나기 전에는 결과 창이 없다");
            key(root,KeyCode.ENTER);
            assertTrue(root.lookupAll(".versus-result").size()==1,"건너뛰면 결과 창이 뜬다");
            root.redraw();
            assertEquals(1,clip.played,"다시 그려도 영상은 다시 재생되지 않는다");
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    @Test void clipIsSkippedForADraw() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(new VersusConfig(VersusRule.TIME_LIMIT,Difficulty.NORMAL,1));
            var clip=new FakeClip();
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            root.setFinishClip(clip);
            new Scene(root,960,640); root.applyCss(); root.layout();
            root.advanceFrame(1100); root.redraw();
            assertTrue(match.result().get().isDraw());
            assertEquals(0,clip.played,"무승부에는 영상이 없다");
            assertEquals(1,root.lookupAll(".versus-result").size());
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
    private static void key(LocalVersusView view,KeyCode code) {
        view.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,"","",code,false,false,false,false));
        view.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED,"","",code,false,false,false,false));
    }
    @Test void aiSideIgnoresKeyboardAndPlaysByItself() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException ready){}
        CountDownLatch done=new CountDownLatch(1); AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try {
            var match=new LocalVersusMatch(VersusConfig.of(VersusRule.NORMAL,Difficulty.NORMAL));
            var root=new LocalVersusView(match,new CanvasBoardRenderer(),()->{},()->{},com.team10.tetris.input.VersusKeyBindings.defaults());
            var mapping = new java.util.EnumMap<>(com.team10.tetris.input.GameKeyBindings.defaults().asMap());
            mapping.put(GameCommand.HOLD, KeyCode.R);
            mapping.put(GameCommand.LEFT, KeyCode.Z);
            root.setAi(new VersusAi(PlayerSide.PLAYER2, AiLevel.HARD, new java.util.Random(1)),
                    new com.team10.tetris.input.GameKeyBindings(mapping));
            new Scene(root,960,640); root.applyCss(); root.layout();
            int start = match.snapshot(PlayerSide.PLAYER1).currentBlock().col();
            key(root, KeyCode.A);
            assertEquals(start, match.snapshot(PlayerSide.PLAYER1).currentBlock().col());
            key(root, KeyCode.Z);
            assertEquals(start - 1, match.snapshot(PlayerSide.PLAYER1).currentBlock().col());
            key(root, KeyCode.Q);
            assertNull(match.snapshot(PlayerSide.PLAYER1).holdBlock());
            key(root, KeyCode.R);
            assertNotNull(match.snapshot(PlayerSide.PLAYER1).holdBlock());
            key(root,KeyCode.SLASH);
            assertNull(match.snapshot(PlayerSide.PLAYER2).holdBlock(),"AI 쪽 키보드 입력은 무시");
            root.advanceFrame(2000);
            assertTrue(match.snapshot(PlayerSide.PLAYER2).score()>0,"AI가 스스로 블록을 내린다");
        }catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS)); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
}
