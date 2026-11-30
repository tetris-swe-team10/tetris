package com.team10.tetris.ui;

import com.team10.tetris.game.*;
import com.team10.tetris.screen.ModeSelectionScreen;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
class ModeSelectionLayoutTest {
    private static void fx(Runnable task) throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));}catch(IllegalStateException initialized){}
        CountDownLatch done=new CountDownLatch(1);AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{try{task.run();}catch(Throwable t){failure.set(t);}finally{done.countDown();}});
        assertTrue(done.await(30,TimeUnit.SECONDS));if(failure.get()!=null)throw new AssertionError(failure.get());
    }
    private static void press(Node node, KeyCode code) {
        node.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }
    @Test void oneScaledScreenFitsEverySizeAndKeepsActions() throws Exception {
        fx(()->{
            AtomicReference<GameMode> chosen=new AtomicReference<>();AtomicReference<Difficulty> level=new AtomicReference<>();
            AtomicInteger records=new AtomicInteger(),back=new AtomicInteger();
            ModeSelectionScreen root=new ModeSelectionScreen((mode,difficulty)->{chosen.set(mode);level.set(difficulty);},
                    records::incrementAndGet,back::incrementAndGet,Difficulty.NORMAL);
            for(int[] size:new int[][]{{960,720},{640,900},{1920,1080},{640,480},{960,720}}) {
                Scene scene=new Scene(root,size[0],size[1]);root.applyCss();root.layout();root.applyCss();root.layout();
                assertTrue(root.lookupAll(".scroll-pane").isEmpty(),"스크롤을 두지 않는다");
                for(var node:root.lookupAll(".mode-start, .mode-footer-button, .mode-chip")) {
                    var bounds=node.localToScene(node.getBoundsInLocal());
                    assertTrue(bounds.getMinX()>=0 && bounds.getMaxX()<=size[0]+1,node+" x "+bounds);
                    assertTrue(bounds.getMinY()>=0 && bounds.getMaxY()<=size[1]+1,node+" y "+bounds);
                }
                capture(scene,"mode-selection-"+size[0]+"x"+size[1]);
                scene.setRoot(new StackPane());
            }
        });
    }
    @Test void aPortraitWindowStacksTheCardsAndALandscapeWindowPutsThemSideBySide() throws Exception {
        fx(()->{
            ModeSelectionScreen root=new ModeSelectionScreen((mode,difficulty)->{},()->{},()->{},Difficulty.NORMAL);
            Scene scene=new Scene(root,640,900);root.applyCss();root.layout();root.applyCss();root.layout();
            var cards=new ArrayList<>(root.lookupAll(".mode-card"));
            assertEquals(2,cards.size());
            var first=cards.get(0).localToScene(cards.get(0).getBoundsInLocal());
            var second=cards.get(1).localToScene(cards.get(1).getBoundsInLocal());
            assertTrue(second.getMinY()>=first.getMaxY(),"세로 창에서는 두 카드가 위아래로 쌓인다: "+first+" / "+second);
            assertEquals(first.getMinX(),second.getMinX(),1,"카드 왼쪽이 같다");
            assertTrue(first.getWidth()>500,"카드가 화면 너비를 쓴다: "+first);
            scene.setRoot(new StackPane());
            Scene wide=new Scene(root,960,640);root.applyCss();root.layout();root.applyCss();root.layout();
            first=cards.get(0).localToScene(cards.get(0).getBoundsInLocal());
            second=cards.get(1).localToScene(cards.get(1).getBoundsInLocal());
            assertTrue(second.getMinX()>first.getMaxX(),"가로 창에서는 나란히 놓인다: "+first+" / "+second);
        });
    }
    @Test void keysAndChipsChooseModeAndDifficultyAndTheStartButtonsUseThem() throws Exception {
        fx(()->{
            AtomicReference<GameMode> chosen=new AtomicReference<>();AtomicReference<Difficulty> level=new AtomicReference<>();
            AtomicInteger records=new AtomicInteger(),back=new AtomicInteger();
            ModeSelectionScreen root=new ModeSelectionScreen((mode,difficulty)->{chosen.set(mode);level.set(difficulty);},
                    records::incrementAndGet,back::incrementAndGet,Difficulty.NORMAL);
            Scene scene=new Scene(root,960,720);root.applyCss();root.layout();
            assertEquals(Difficulty.NORMAL,root.selectedDifficulty());
            press(root,KeyCode.ENTER);
            assertEquals(GameMode.NORMAL,chosen.get());assertEquals(Difficulty.NORMAL,level.get());
            press(root,KeyCode.DOWN);assertEquals(Difficulty.HARD,root.selectedDifficulty());
            press(root,KeyCode.DOWN);assertEquals(Difficulty.EASY,root.selectedDifficulty(),"아래로 가면 처음으로 돌아온다");
            press(root,KeyCode.UP);assertEquals(Difficulty.HARD,root.selectedDifficulty());
            press(root,KeyCode.RIGHT);press(root,KeyCode.ENTER);
            assertEquals(GameMode.ITEM,chosen.get());assertEquals(Difficulty.HARD,level.get(),"아이템 모드도 고른 난이도를 쓴다");
            root.lookupAll(".mode-chip").stream().map(n->(Button)n).filter(b->b.getText().contains("EASY")).findFirst().orElseThrow().fire();
            assertEquals(Difficulty.EASY,root.selectedDifficulty());
            ((Button)root.lookupAll(".mode-start").stream().filter(n->((Button)n).getText().contains("일반")).findFirst().orElseThrow()).fire();
            assertEquals(GameMode.NORMAL,chosen.get());assertEquals(Difficulty.EASY,level.get());
            root.lookupAll(".mode-footer-button").stream().map(n->(Button)n).filter(b->b.getText().equals("기록 보기")).findFirst().orElseThrow().fire();
            assertEquals(1,records.get());
            press(root,KeyCode.ESCAPE);assertEquals(1,back.get());
            scene.setRoot(new StackPane());
        });
    }
    @Test void gameShowsActualModeAndDifficultyForAllSixSessions() throws Exception {
        fx(()->{
            for(GameMode mode:GameMode.values())for(Difficulty difficulty:Difficulty.values()) {
                GameEngine engine=new GameEngine(new GameConfig(mode,difficulty));GameView root=new GameView(engine);
                Scene scene=new Scene(root,960,720);root.applyCss();root.layout();
                Label modeLabel=(Label)root.lookup("#current-mode"), level=(Label)root.lookup("#current-difficulty");
                Label speed = (Label) root.lookup("#current-speed");
                assertEquals(mode + " 모드", modeLabel.getText());
                assertEquals(difficulty.toString().toUpperCase(), level.getText());
                assertEquals("보통 속도", speed.getText());
                for(Label label:List.of(modeLabel, level, speed)) {
                    var bounds=label.localToScene(label.getBoundsInLocal());
                    assertTrue(bounds.getMinX()>=0 && bounds.getMaxX()<=960);
                    assertTrue(bounds.getMinY()>=0 && bounds.getMaxY()<=720);
                }
                capture(scene,"session-"+mode.name()+"-"+difficulty.name());
                root.getEngine().pause();root.redraw();assertEquals(difficulty.toString().toUpperCase(), level.getText());
                assertEquals("보통 속도", speed.getText());
                scene.setRoot(new StackPane());
            }
        });
    }
    private static void capture(Scene scene,String name) {
        try {
            var image=scene.snapshot(null);BufferedImage png=new BufferedImage((int)image.getWidth(),(int)image.getHeight(),BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<png.getHeight();y++)for(int x=0;x<png.getWidth();x++)png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
            Path file=Path.of("build/ui-smoke/"+name+".png");Files.createDirectories(file.getParent());ImageIO.write(png,"png",file.toFile());
        }catch(java.io.IOException error){throw new AssertionError(error);}
    }
}
