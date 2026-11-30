package com.team10.tetris.audio;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import org.junit.jupiter.api.Test;
import com.team10.tetris.multi.MultiGameView;
import com.team10.tetris.p2p.P2pGameView;
import com.team10.tetris.screen.StartScreen;
import com.team10.tetris.settings.SettingsScreen;
import com.team10.tetris.ui.GameOverView;
import com.team10.tetris.ui.GameView;
import com.team10.tetris.ui.LocalVersusView;
import com.team10.tetris.ui.ScoreboardView;
import javafx.scene.layout.StackPane;

class MenuMusicTest {
    @Test void allThreeGameplayTracksArePackaged() throws Exception {
        assertEquals(3, MenuMusic.GAME_RESOURCES.size());
        assertEquals(3, MenuMusic.GAME_RESOURCES.stream().distinct().count());
        for (String resource : MenuMusic.GAME_RESOURCES) {
            try (var input = MenuMusic.class.getResourceAsStream(resource)) {
                assertNotNull(input, resource);
                assertTrue(input.read() >= 0, resource);
            }
        }
    }

    @Test void recognizesGameViewsAndStandaloneMenuTypes() {
        for (Class<?> type : new Class<?>[]{GameView.class, LocalVersusView.class, P2pGameView.class, MultiGameView.class})
            assertTrue(MenuMusic.isGameplayScreen(type), type.getSimpleName());
        for (Class<?> type : new Class<?>[]{StartScreen.class, SettingsScreen.class,
                ScoreboardView.class, GameOverView.class, StackPane.class})
            assertFalse(MenuMusic.isGameplayScreen(type), type.getSimpleName());
    }

    @Test void playerFailureDoesNotBlockScreensOrRetryOnEveryTransition() {
        AtomicInteger attempts = new AtomicInteger();
        MusicPlaylist music = new MusicPlaylist(List.of(MenuMusic.RESOURCE), track -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("Simulated unavailable audio device");
        });
        music.setPlaying(false);
        assertEquals(0, attempts.get());
        assertDoesNotThrow(() -> music.setPlaying(true));
        music.setPlaying(false);
        music.setPlaying(true);
        assertEquals(1, attempts.get());
        music.close();
        music.setPlaying(true);
        assertEquals(1, attempts.get());
    }
}
