package com.team10.tetris.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.team10.tetris.game.*;
import com.team10.tetris.score.ScoreboardManager;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** V13 게임 종료 화면(2-1·2-2): 순위에 못 들면 큰 버튼, 들면 이름 입력과 작은 버튼, 저장하면 NEW 줄이 강조된다. */
@Tag("ui")
class V13GameOverViewTest {
    private static final GameConfig NORMAL = new GameConfig(GameMode.NORMAL, Difficulty.NORMAL);
    @TempDir Path temp;

    private static void fx(Runnable body) throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); } catch (IllegalStateException started) { }
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try { body.run(); } catch (Throwable error) { failure.set(error); } finally { done.countDown(); }
        });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void capture(Scene scene, String name) {
        try {
            var image = scene.snapshot(null);
            BufferedImage png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < png.getHeight(); y++)
                for (int x = 0; x < png.getWidth(); x++) png.setRGB(x, y, image.getPixelReader().getArgb(x, y));
            Path file = Path.of("build/ui-smoke/" + name + ".png");
            Files.createDirectories(file.getParent());
            ImageIO.write(png, "png", file.toFile());
        } catch (java.io.IOException error) { throw new AssertionError(error); }
    }

    private ScoreboardManager seeded() throws Exception {
        ScoreboardManager manager = new ScoreboardManager(temp.resolve("scores.tsv"));
        String[] names = {"HAN", "MINJI", "SEO", "JUNHO", "YUNA", "DOHA", "KAI", "BORA", "TAE", "RIN"};
        for (int i = 0; i < names.length; i++)
            manager.saveAndGetRank(names[i], 48200 - i * 3000, 31 - i, GameMode.NORMAL, Difficulty.NORMAL);
        return manager;
    }

    @Test void lowScoreShowsTheBigButtonsAndNoNameEntry() throws Exception {
        ScoreboardManager manager = seeded();
        fx(() -> {
            GameOverView view = new GameOverView(manager);
            Scene scene = new Scene(view, 1180, 750);
            GameEngine engine = new GameEngine(NORMAL);
            view.showResult(100, 2, NORMAL, engine.snapshot());
            view.applyCss(); view.layout();
            assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label) n).getText().equals("000100")));
            assertFalse(view.lookup(".v13-input").getParent().isVisible(), "순위에 못 들면 이름 입력이 없다");
            Label x = new Label("exp"); x.setStyle("-fx-font-family: 'East Sea Dokdo';");
            view.getChildren().add(x); view.applyCss(); view.layout();
            Label t = (Label) view.lookup(".v13-modal-title");
            assertEquals(AppFonts.TITLE_FAMILY, ((Label) view.lookup(".v13-modal-title")).getFont().getFamily());
            capture(scene, "v13-game-over");
        });
    }

    @Test void rankingScoreAsksForANameThenHighlightsTheNewRow() throws Exception {
        ScoreboardManager manager = seeded();
        fx(() -> {
            GameOverView view = new GameOverView(manager);
            Scene scene = new Scene(view, 1180, 750);
            view.showResult(38400, 26, NORMAL, new GameEngine(NORMAL).snapshot());
            view.applyCss(); view.layout();
            TextField name = (TextField) view.lookup(".v13-input");
            assertTrue(name.getParent().isVisible(), "순위에 들면 이름 입력이 보인다");
            name.setText("SEOUL");
            capture(scene, "v13-game-over-entry");
            view.lookupAll(".button").stream().map(n -> (javafx.scene.control.Button) n)
                    .filter(b -> b.getText().equals("저장")).findFirst().orElseThrow().fire();
            view.applyCss(); view.layout();
            assertTrue(view.lookupAll(".label").stream().anyMatch(n -> ((Label) n).getText().equals("5위에 올랐어요!")));
            assertEquals(1, view.lookupAll(".v13-row-new").size());
            assertFalse(name.getParent().isVisible());
            capture(scene, "v13-game-over-saved");
        });
    }
}
