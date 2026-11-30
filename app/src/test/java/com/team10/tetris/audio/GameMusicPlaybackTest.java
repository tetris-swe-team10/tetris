package com.team10.tetris.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import javafx.application.Platform;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.layout.StackPane;
import com.team10.tetris.game.GameConfig;
import com.team10.tetris.game.GameEngine;
import com.team10.tetris.ui.GameView;

@Tag("ui")
class GameMusicPlaybackTest {
    private final Map<String, CountDownLatch> progress = new ConcurrentHashMap<>();
    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(20, TimeUnit.SECONDS);
    }

    private MusicPlaylist playlist(List<String> resources, String name,
            Map<Integer, MediaPlayer> players, BlockingQueue<String> started) {
        return new MusicPlaylist(resources, track -> {
            var resource = MenuMusic.class.getResource(resources.get(track));
            assertNotNull(resource);
            MediaPlayer player = new MediaPlayer(new Media(resource.toExternalForm()));
            player.setMute(true);
            player.setOnPlaying(() -> started.add(name + track));
            CountDownLatch advancing = new CountDownLatch(1);
            progress.put(name + track, advancing);
            player.currentTimeProperty().addListener((o, oldTime, time) -> {
                if (time.toMillis() >= 100) advancing.countDown();
            });
            players.put(track, player);
            return player;
        });
    }

    private void awaitIntroPosition(MediaPlayer player) throws Exception {
        CompletableFuture<Void> sought = new CompletableFuture<>();
        fx(() -> {
            if (player.getCurrentTime().toMillis() >= 110_500) sought.complete(null);
            else player.currentTimeProperty().addListener((o, oldTime, time) -> {
                if (time.toMillis() >= 110_500) sought.complete(null);
            });
            return null;
        });
        sought.get(15, TimeUnit.SECONDS);
        assertTrue(fx(() -> player.getCurrentTime().toMillis()) < 115_000,
                "New games should start near 1:51");
    }

    @Test void menuStartsAt111GamesCycleThreeTracksAndRepeatFromZero() throws Exception {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException alreadyStarted) { }
        BlockingQueue<String> started = new LinkedBlockingQueue<>();
        Map<Integer, MediaPlayer> menuPlayers = new HashMap<>(), gamePlayers = new HashMap<>();
        MenuMusic music = fx(() -> new MenuMusic(
                playlist(List.of(MenuMusic.RESOURCE), "menu", menuPlayers, started),
                playlist(MenuMusic.GAME_RESOURCES, "game", gamePlayers, started)));
        GameView game = fx(() -> new GameView(new GameEngine(GameConfig.DEFAULT)));
        try {
            fx(() -> { music.updateForScreen(new StackPane()); return null; });
            assertEquals("menu0", started.poll(15, TimeUnit.SECONDS));
            awaitIntroPosition(fx(() -> menuPlayers.get(0)));
            fx(() -> { menuPlayers.get(0).getOnEndOfMedia().run(); return null; });
            assertEquals("menu0", started.poll(15, TimeUnit.SECONDS));
            assertTrue(fx(() -> menuPlayers.get(0).getCurrentTime().toMillis()) < 5_000);
            fx(() -> { music.updateForScreen(game); return null; });
            assertEquals("game0", started.poll(15, TimeUnit.SECONDS));
            MediaPlayer first = fx(() -> gamePlayers.get(0));
            assertTrue(fx(() -> first.getCurrentTime().toMillis()) < 5_000);
            double beforeSettings = fx(() -> first.getCurrentTime().toMillis());
            fx(() -> {
                StackPane settingsOverGame = new StackPane(game, new StackPane());
                music.updateForScreen(settingsOverGame);
                assertEquals(MediaPlayer.Status.PLAYING, first.getStatus());
                assertEquals(MediaPlayer.Status.PAUSED, menuPlayers.get(0).getStatus());
                settingsOverGame.getChildren().remove(game);
                music.updateForScreen(game);
                assertTrue(first.getCurrentTime().toMillis() >= beforeSettings - 10);
                return null;
            });
            assertNull(started.poll(150, TimeUnit.MILLISECONDS), "Settings must not restart either track");
            fx(() -> { first.getOnEndOfMedia().run(); return null; });
            assertEquals("game0", started.poll(15, TimeUnit.SECONDS));
            assertEquals(1, fx(() -> gamePlayers.size()));
            fx(() -> {
                assertTrue(first.getCurrentTime().toMillis() < 5_000, "The loop must return to 0:00");
                music.updateForScreen(new GameView(new GameEngine(GameConfig.DEFAULT)));
                return null;
            });
            assertEquals("game1", started.poll(15, TimeUnit.SECONDS));
            MediaPlayer second = fx(() -> gamePlayers.get(1));
            assertTrue(fx(() -> second.getCurrentTime().toMillis()) < 5_000);
            fx(() -> { second.getOnEndOfMedia().run(); return null; });
            assertEquals("game1", started.poll(15, TimeUnit.SECONDS));
            assertTrue(fx(() -> second.getCurrentTime().toMillis()) < 5_000);
            fx(() -> { music.updateForScreen(new GameView(new GameEngine(GameConfig.DEFAULT))); return null; });
            assertEquals("game2", started.poll(15, TimeUnit.SECONDS));
            MediaPlayer third = fx(() -> gamePlayers.get(2));
            assertTrue(fx(() -> third.getCurrentTime().toMillis()) < 5_000);
            fx(() -> { third.getOnEndOfMedia().run(); return null; });
            assertEquals("game2", started.poll(15, TimeUnit.SECONDS));
            assertEquals(3, fx(() -> gamePlayers.size()));
            assertTrue(fx(() -> third.getCurrentTime().toMillis()) < 5_000);
            fx(() -> { music.updateForScreen(new GameView(new GameEngine(GameConfig.DEFAULT))); return null; });
            assertEquals("game0", started.poll(15, TimeUnit.SECONDS));
            assertTrue(fx(() -> first.getCurrentTime().toMillis()) < 5_000);
            fx(() -> { music.playDemoTrack(); return null; });
            assertEquals("game2", started.poll(15, TimeUnit.SECONDS));
            assertEquals(46_000, fx(() -> third.getStartTime().toMillis()));
            CompletableFuture<Void> demoPosition = new CompletableFuture<>();
            fx(() -> {
                if (third.getCurrentTime().toSeconds() >= 45.5) demoPosition.complete(null);
                third.currentTimeProperty().addListener((o, oldTime, time) -> {
                    if (time.toSeconds() >= 45.5) demoPosition.complete(null);
                });
                return null;
            });
            demoPosition.get(15, TimeUnit.SECONDS);
            assertTrue(fx(() -> third.getCurrentTime().toSeconds()) < 50);
            fx(() -> { third.getOnEndOfMedia().run(); return null; });
            assertEquals("game2", started.poll(15, TimeUnit.SECONDS));
            assertEquals(0, fx(() -> third.getStartTime().toMillis()));
        } finally { fx(() -> { music.close(); return null; }); }
    }

}
