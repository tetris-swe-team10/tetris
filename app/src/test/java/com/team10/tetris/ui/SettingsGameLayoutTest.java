package com.team10.tetris.ui;

import com.team10.tetris.screen.*;
import com.team10.tetris.input.MenuKeyBindings;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
class SettingsGameLayoutTest {
    @Test void settingsAndGameScreens() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));} catch(IllegalStateException ready) {}
        CountDownLatch done=new CountDownLatch(1);
        AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{
            try {
                for(int[] size:new int[][]{{960,720},{640,900},{1920,1080}}) {
                for(boolean settings:new boolean[]{true,false}) {
                    javafx.scene.layout.Region view=settings ? new com.team10.tetris.settings.SettingsScreen(
                            new com.team10.tetris.settings.GameSettings(), mode->{},()->{},()->{})
                            : new GameView(new com.team10.tetris.game.GameEngine(com.team10.tetris.game.GameConfig.DEFAULT));
                    Scene scene=new Scene(view,size[0],size[1]);
                    scene.getStylesheets().add(getClass().getResource("/com/team10/tetris/settings.css").toExternalForm());
                    view.applyCss(); view.layout();
                    if (!settings) {
                        for (var node : view.lookupAll(".button")) {
                            var bounds = node.localToScene(node.getBoundsInLocal());
                            assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= size[0]);
                            assertTrue(bounds.getMinY() >= 0 && bounds.getMaxY() <= size[1]);
                        }
                    }
                    WritableImage image=scene.snapshot(null);
                    BufferedImage png=new BufferedImage(size[0],size[1],BufferedImage.TYPE_INT_ARGB);
                    for(int y=0;y<size[1];y++)for(int x=0;x<size[0];x++)png.setRGB(x,y,image.getPixelReader().getArgb(x,y));
                    Path out=Path.of("build/ui-smoke/"+(settings?"settings-":"game-")+size[0]+"x"+size[1]+".png");
                    Files.createDirectories(out.getParent()); ImageIO.write(png,"png",out.toFile());
                    scene.setRoot(new javafx.scene.layout.StackPane());
                }
                }
            }catch(Throwable t){failure.set(t);}finally{done.countDown();}
        });
        assertTrue(done.await(30,TimeUnit.SECONDS));
        if(failure.get()!=null)throw new AssertionError(failure.get());
    }

    @Test void portraitSettingsShowRowDescriptionsTwoColumnPreviewAndOneButtonRow() throws Exception {
        try {Platform.startup(()->Platform.setImplicitExit(false));} catch(IllegalStateException ready) {}
        CountDownLatch done=new CountDownLatch(1);
        AtomicReference<Throwable> failure=new AtomicReference<>();
        Platform.runLater(()->{
            try {
                var screen=new com.team10.tetris.settings.SettingsScreen(new com.team10.tetris.settings.GameSettings(),mode->{},()->{},()->{});
                Scene scene=new Scene(screen,640,900);
                screen.applyCss(); screen.layout(); screen.applyCss(); screen.layout();
                java.util.function.Function<String,javafx.scene.control.Label> label=text->screen.lookupAll(".label").stream()
                        .map(n->(javafx.scene.control.Label)n).filter(l->text.equals(l.getText())).findFirst().orElseThrow();
                var difficultyHelp=label.apply("게임 시작 때 고르는 난이도와 같은 값입니다. 줄 삭제에 따른 가속량이 난이도에 따릅니다.");
                assertTrue(difficultyHelp.isVisible()&&difficultyHelp.isManaged(),"세로 화면은 행마다 설명이 보인다");
                var preview=label.apply("PREVIEW").localToScene(label.apply("PREVIEW").getBoundsInLocal());
                var keys=label.apply("KEYS").localToScene(label.apply("KEYS").getBoundsInLocal());
                assertTrue(keys.getMinX()>preview.getMaxX(),"미리보기와 KEYS가 왼쪽·오른쪽 두 칸이다: "+preview+" / "+keys);
                assertEquals(keys.getMinY(),preview.getMinY(),2,"두 칸의 윗줄이 같다");
                Button back=(Button)screen.lookupAll(".button").stream().filter(n->((Button)n).getText().equals("시작 화면으로")).findFirst().orElseThrow();
                Button reset=(Button)screen.lookup("#reset-settings"),save=(Button)screen.lookup("#save-settings");
                var b=back.localToScene(back.getBoundsInLocal()); var r=reset.localToScene(reset.getBoundsInLocal()); var sv=save.localToScene(save.getBoundsInLocal());
                assertEquals(b.getMinY(),r.getMinY(),1,"버튼 세 개가 한 줄이다");
                assertEquals(r.getMinY(),sv.getMinY(),1);
                assertTrue(b.getMaxX()<=r.getMinX()&&r.getMaxX()<=sv.getMinX(),"순서는 시작 화면으로 · 설정 초기화 · 설정 저장");
                assertEquals(40,b.getHeight(),1);assertEquals(166,sv.getWidth(),1);
                assertTrue(sv.getMaxY()<=900&&sv.getMaxX()<=640,"저장 버튼이 화면 안에 있다: "+sv);
                scene.setRoot(new javafx.scene.layout.StackPane());

                var wide=new com.team10.tetris.settings.SettingsScreen(new com.team10.tetris.settings.GameSettings(),mode->{},()->{},()->{});
                new Scene(wide,960,720);
                wide.applyCss(); wide.layout(); wide.applyCss(); wide.layout();
                var help=wide.lookupAll(".label").stream().map(n->(javafx.scene.control.Label)n)
                        .filter(l->l.getText().startsWith("게임 시작 때 고르는 난이도")).findFirst().orElseThrow();
                assertFalse(help.isVisible()||help.isManaged(),"가로 화면에는 행 설명이 없다");
            }catch(Throwable t){failure.set(t);}finally{done.countDown();}
        });
        assertTrue(done.await(30,TimeUnit.SECONDS));
        if(failure.get()!=null)throw new AssertionError(failure.get());
    }
}
